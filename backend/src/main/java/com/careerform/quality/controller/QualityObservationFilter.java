package com.careerform.quality.controller;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import lombok.RequiredArgsConstructor;

import com.careerform.quality.service.QualityObservationCapture;
import com.careerform.quality.service.QualityScope;
import com.careerform.quality.service.QualityAsyncService;
import com.careerform.quality.service.QualityAsyncService.Observation;
import com.careerform.quality.QualityCollectionService.RequestEvent;

@Component
@Order(-100)
@ConditionalOnProperty(prefix = "career-form.quality", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
public final class QualityObservationFilter extends OncePerRequestFilter {
    private static final Logger log = LoggerFactory.getLogger(QualityObservationFilter.class);
    private static final Set<String> PATHS = Set.of("/api/v1/fields/analyze", "/api/v1/preparation/analyze",
        "/api/v1/generic/interaction-decisions", "/api/v1/generic/sections/classify", "/api/v1/generic/fields/analyze");
    private final QualityAsyncService observations;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !PATHS.contains(request.getRequestURI()) || !request.getMethod().equals("POST");
    }

    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain chain
    ) throws IOException, ServletException {
        try (QualityScope scope = QualityScope.open()) {
            boolean failed = false;
            try {
                chain.doFilter(request, response);
            } catch (IOException | ServletException | RuntimeException exception) {
                failed = true;
                throw exception;
            } finally {
                if (!scope.observed()) {
                    try {
                        String operation = operation(request.getRequestURI());
                        int status = failed ? 500 : response.getStatus();
                        long duration = scope.durationMs();
                        observations.observeCaptured(budget -> {
                            RequestEvent event = RequestEvent.of(operation, status, duration, null,
                                budget.calls(scope.calls()));
                            return new QualityObservationCapture(Observation.of(null, "UNKNOWN", null, false,
                                "UNKNOWN", null, null, null, event, null), null);
                        });
                    } catch (RuntimeException exception) {
                        log.warn("QUALITY_REQUEST_OBSERVATION_UNAVAILABLE");
                    }
                }
            }
        }
    }

    private String operation(String path) {
        return path.contains("fields") ? "FIELDS" : path.contains("preparation") ? "PREPARATION" : "INTERACTION";
    }
}
