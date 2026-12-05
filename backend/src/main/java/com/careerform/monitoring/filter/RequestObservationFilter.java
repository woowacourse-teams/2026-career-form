package com.careerform.monitoring.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerMapping;

@Component
public class RequestObservationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RequestObservationFilter.class);
    private static final Set<String> METHODS = Set.of("GET", "POST", "PUT", "PATCH", "DELETE", "HEAD", "OPTIONS");
    private static final String FILL_ID_HEADER = "X-Career-Form-Fill-Id";
    private static final Pattern FILL_ID = Pattern.compile(
        "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    private final String environment;

    public RequestObservationFilter(@Value("${management.metrics.tags.env:local}") String environment) {
        this.environment = environment;
    }

    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain chain
    ) throws ServletException, IOException {
        String requestId = UUID.randomUUID().toString();
        String fillId = fillId(request);
        String previous = MDC.get("requestId");
        String previousFillId = MDC.get("fillId");
        long started = System.nanoTime();
        response.setHeader("X-Request-Id", requestId);
        MDC.put("requestId", requestId);
        setOrClear("fillId", fillId);
        try {
            chain.doFilter(request, response);
            record(request, response.getStatus(), started, requestId, fillId, "none");
        } catch (ServletException | IOException | RuntimeException exception) {
            record(request, 500, started, requestId, fillId, exception.getClass().getSimpleName());
            throw exception;
        } finally {
            setOrClear("requestId", previous);
            setOrClear("fillId", previousFillId);
        }
    }

    private static String fillId(HttpServletRequest request) {
        String value = request.getHeader(FILL_ID_HEADER);
        return value != null && FILL_ID.matcher(value).matches() ? value : null;
    }

    private static void setOrClear(String key, String value) {
        if (value == null) {
            MDC.remove(key);
        } else {
            MDC.put(key, value);
        }
    }

    private void record(
        HttpServletRequest request,
        int status,
        long started,
        String requestId,
        String fillId,
        String failure
    ) {
        Object matched = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        String route = matched == null || "/**".equals(matched.toString()) ? "UNKNOWN" : matched.toString();
        String method = METHODS.contains(request.getMethod()) ? request.getMethod() : "OTHER";
        log.info("API_RESULT env={} service=career-form-backend method={} route={} status={} durationMs={} "
                + "requestId={} fillId={} failure={}",
            environment, method, route, status,
            TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started), requestId,
            fillId == null ? "none" : fillId, failure);
    }
}
