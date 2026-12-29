package com.careerform.quality.controller;

import java.lang.reflect.Type;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.RequestBodyAdviceAdapter;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest;
import com.careerform.formanalysis.adapter.field.api.dto.response.FieldsAnalysisResponse;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest;
import com.careerform.formanalysis.adapter.preparation.api.dto.response.PreparationAnalysisResponse;
import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest;
import com.careerform.formanalysis.generic.interaction.api.dto.response.InteractionDecisionResponse;
import com.careerform.formanalysis.policy.application.routing.AnalysisRouteObserver.Decision;
import com.careerform.formanalysis.policy.application.routing.RouteKind;
import com.careerform.quality.QualityCollectionService.AiCall;
import com.careerform.quality.QualityCollectionService.RequestEvent;
import com.careerform.quality.service.QualityAsyncService.Observation;
import com.careerform.quality.service.QualityAsyncService;
import com.careerform.quality.service.QualityCaptureBudget;
import com.careerform.quality.service.QualityCapturedSnapshot;
import com.careerform.quality.service.QualityObservationCapture;
import com.careerform.quality.service.QualityPublicLinks;
import com.careerform.quality.service.QualityScope;

@ControllerAdvice
@ConditionalOnProperty(prefix = "career-form.quality", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
public final class QualityBodyAdvice extends RequestBodyAdviceAdapter implements ResponseBodyAdvice<Object> {
    private static final Logger log = LoggerFactory.getLogger(QualityBodyAdvice.class);
    private final QualityAsyncService observations;

    @Override
    public boolean supports(MethodParameter parameter, Type type, Class<? extends HttpMessageConverter<?>> converter) {
        return type == FieldsAnalysisRequest.class || type == PreparationAnalysisRequest.class
            || type == InteractionDecisionRequest.class;
    }

    @Override
    public Object afterBodyRead(
        Object body,
        HttpInputMessage input,
        MethodParameter parameter,
        Type type,
        Class<? extends HttpMessageConverter<?>> converter
    ) {
        QualityScope.current().ifPresent(scope -> scope.request(body));
        return body;
    }

    @Override
    public boolean supports(MethodParameter parameter, Class<? extends HttpMessageConverter<?>> converter) {
        return QualityScope.current().isPresent();
    }

    @Override
    public Object beforeBodyWrite(
        Object body,
        MethodParameter parameter,
        MediaType contentType,
        Class<? extends HttpMessageConverter<?>> converter,
        ServerHttpRequest request,
        ServerHttpResponse response
    ) {
        QualityScope scope = QualityScope.current().orElse(null);
        if (scope == null || scope.observed()) { return body; }
        try {
            scope.observed(true);
            observations.observeCaptured(budget -> capture(scope, body, request, response, budget));
            response.getHeaders().set("Cache-Control", "no-store");
        } catch (RuntimeException exception) {
            log.warn("QUALITY_RESPONSE_OBSERVATION_UNAVAILABLE");
        }
        return body;
    }

    private QualityObservationCapture capture(
        QualityScope scope,
        Object body,
        ServerHttpRequest request,
        ServerHttpResponse response,
        QualityCaptureBudget budget
    ) {
        QualityCapturedSnapshot snapshot =
            scope.request() instanceof FieldsAnalysisRequest fields && body instanceof FieldsAnalysisResponse result
            ? QualityCapturedSnapshot.from(fields, result, budget) : null;
        String host = budget.text(scope.request() instanceof FieldsAnalysisRequest fields ? fields.site().host()
            : scope.request() instanceof PreparationAnalysisRequest preparation ? preparation.site().host()
            : scope.request() instanceof InteractionDecisionRequest interaction ? interaction.site().host() : "UNKNOWN", 253);
        Decision decision = scope.decision().orElse(null);
        String route =
            decision == null ? "UNKNOWN" : decision.kind() == RouteKind.GENERIC ? "GENERIC" : decision.greeting() ? "GREETING"
            : decision.companyKey() != null ? "STATIC" : "UNKNOWN";
        String publicLink = snapshot == null
            ? null
            : budget.text(QualityPublicLinks.validate(host, request.getHeaders().getFirst("X-Career-Form-Public-Application")), 512);
        String connection = observations.connection(request.getHeaders().getFirst("X-Career-Form-Quality-Run"),
            request.getHeaders().getFirst("X-Career-Form-Quality-Key"));
        budget.text(connection, 64);
        String extension = budget.text(request.getHeaders().getFirst("X-Career-Form-Version"), 128);
        List<AiCall> calls = budget.calls(scope.calls());
        RequestEvent event = RequestEvent.of(decision == null ? "UNKNOWN" : decision.operation().name(),
            response instanceof ServletServerHttpResponse servlet ? servlet.getServletResponse().getStatus() : 200,
            scope.durationMs(), null, calls, decision == null ? "UNKNOWN" : decision.kind().name(),
            budget.text(MDC.get("requestId"), 128), resultState(body), Map.of());
        Observation metadata = Observation.of(connection, host,
            budget.text(decision == null ? null : decision.companyKey(), 128),
            decision != null && decision.greeting(), route, decision == null ? null : decision.policyVersion(), extension, publicLink,
            event, null);
        return new QualityObservationCapture(metadata, snapshot);
    }

    private String resultState(Object body) {
        if (body instanceof FieldsAnalysisResponse fields) {
            if (fields.blockCode() != null) { return fields.blockCode().name(); }
            if (fields.warningCodes() != null && fields.warningCodes().contains(FieldsAnalysisResponse.WarningCode.LLM_UNAVAILABLE)) {
                return "LLM_UNAVAILABLE";
            }
            return fields.analysisStatus().name();
        }
        if (body instanceof PreparationAnalysisResponse preparation) {
            if (preparation.blockCode() != null) { return preparation.blockCode().name(); }
            if (preparation.warningCodes() != null
                && preparation.warningCodes().contains(PreparationAnalysisResponse.WarningCode.LLM_UNAVAILABLE)) {
                return "LLM_UNAVAILABLE";
            }
            return preparation.analysisStatus().name();
        }
        if (body instanceof InteractionDecisionResponse interaction) { return interaction.status().name(); }
        return "UNKNOWN";
    }
}
