package com.careerform.quality.controller;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.careerform.quality.service.QualityAccess;
import com.careerform.quality.service.QualityAccess.LoginStatus;

@Component
@Order(-90)
public final class QualityApiFilter extends OncePerRequestFilter {
    private static final String PREFIX = "/api/v1/quality";
    private static final String NOTIFICATION_ADMIN_PREFIX = "/api/v1/notifications/admin";
    private static final String EVALUATION_PREFIX = "/api/v1/evaluations";
    private final QualityAccess access;

    public QualityApiFilter(QualityAccess access) {
        this.access = access;
    }

    @Autowired
    public QualityApiFilter(ObjectProvider<QualityAccess> access) {
        this.access = access.getIfAvailable();
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return !path.startsWith(PREFIX + "/") && !path.startsWith(NOTIFICATION_ADMIN_PREFIX + "/")
            && !path.equals(NOTIFICATION_ADMIN_PREFIX)
            && !path.startsWith(EVALUATION_PREFIX + "/") && !path.equals(EVALUATION_PREFIX) && !managementPage(path);
    }

    /** 품질 확인 목록, 공고 알림 관리 화면, AI 평가 화면은 같은 공용 비밀번호 로그인 틀을 쓴다. */
    private static boolean managementPage(String path) {
        return path.equals("/quality") || path.startsWith("/quality/") || path.equals("/notifications")
            || path.startsWith("/notifications/")
            || path.equals("/evaluations") || path.startsWith("/evaluations/");
    }

    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain chain
    ) throws ServletException, IOException {
        secureHeaders(response);
        if (access == null) {
            reject(response, 404);
            return;
        }
        String path = request.getRequestURI();
        if (managementPage(path)) {
            if (!access.configured()) {
                reject(response, 503);
                return;
            }
            chain.doFilter(request, response);
            return;
        }
        boolean writing = !request.getMethod().equals("GET") && !request.getMethod().equals("HEAD");
        boolean reporting =
            path.matches(PREFIX + "/executions/[A-Za-z0-9_-]+/report") && request.getMethod().equals("POST");
        boolean registering = path.equals(PREFIX + "/executions") && request.getMethod().equals("POST");
        boolean login = path.equals(PREFIX + "/login") && request.getMethod().equals("POST");
        if (!reporting && !registering && !sameOrigin(request)) {
            reject(response, 403);
            return;
        }
        if (!reporting && !registering && !login) {
            boolean query = (path.equals(PREFIX + "/stats") || path.equals(PREFIX + "/stats/sites"))
                && request.getMethod().equals("GET") && access.canQuery(bearer(request));
            if (!query) {
                LoginStatus status = access.login(password(request), request.getRemoteAddr()).status();
                if (status != LoginStatus.OK) {
                    reject(response, status == LoginStatus.THROTTLED ? 429
                        : status == LoginStatus.NOT_CONFIGURED ? 503 : 401);
                    return;
                }
            }
        }
        if (writing) {
            int cap = login || registering ? 4096 : 128 * 1024;
            byte[] body = request.getInputStream().readNBytes(cap + 1);
            if (body.length > cap) {
                reject(response, 413);
                return;
            }
            chain.doFilter(new BufferedRequest(request, body), response);
        } else {
            chain.doFilter(request, response);
        }
    }

    public static String claimant(HttpServletRequest request) { return request.getHeader("X-Quality-Claimant"); }

    private String password(HttpServletRequest request) {
        String authorization = request.getHeader("Authorization");
        if (authorization == null || !authorization.startsWith("Basic ") || authorization.length() > 8192) { return null; }
        try {
            String decoded = new String(Base64.getDecoder().decode(authorization.substring(6)), StandardCharsets.UTF_8);
            return decoded.startsWith("quality:") ? decoded.substring(8) : null;
        } catch (IllegalArgumentException exception) { return null; }
    }

    public static String bearer(HttpServletRequest request) {
        String authorization = request.getHeader("Authorization");
        return authorization != null && authorization.startsWith("Bearer ") ? authorization.substring(7) : null;
    }

    private boolean sameOrigin(HttpServletRequest request) {
        String origin = request.getHeader("Origin");
        if (origin == null) { return true; }
        try {
            URI uri = URI.create(origin);
            String scheme = request.isSecure() ? "https" : "http";
            int port = uri.getPort() < 0 ? (scheme.equals("https") ? 443 : 80) : uri.getPort();
            return scheme.equals(uri.getScheme()) && uri.getUserInfo() == null && uri.getRawQuery() == null
                && uri.getRawFragment() == null && (uri.getRawPath() == null || uri.getRawPath().isEmpty())
                && request.getServerName().equalsIgnoreCase(uri.getHost()) && request.getServerPort() == port;
        } catch (IllegalArgumentException exception) { return false; }
    }

    private void secureHeaders(HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("Referrer-Policy", "no-referrer");
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("X-Frame-Options", "DENY");
        response.setHeader("Content-Security-Policy", "default-src 'self'; script-src 'self'; style-src 'self'; "
            + "object-src 'none'; base-uri 'none'; frame-ancestors 'none'");
    }

    private void reject(HttpServletResponse response, int status) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.getWriter().write("{\"error\":\"QUALITY_ACCESS_UNAVAILABLE\"}");
    }

    private static final class BufferedRequest extends HttpServletRequestWrapper {
        private final byte[] body;
        private BufferedRequest(HttpServletRequest request, byte[] body) {
            super(request);
            this.body = body;
        }
        @Override public int getContentLength() { return body.length; }
        @Override public long getContentLengthLong() { return body.length; }
        @Override public ServletInputStream getInputStream() {
            return new ServletInputStream() {
                private final ByteArrayInputStream input = new ByteArrayInputStream(body);
                @Override public int read() { return input.read(); }
                @Override public boolean isFinished() { return input.available() == 0; }
                @Override public boolean isReady() { return true; }
                @Override public void setReadListener(ReadListener listener) { throw new UnsupportedOperationException(); }
            };
        }
    }
}
