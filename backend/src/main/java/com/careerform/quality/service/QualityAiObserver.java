package com.careerform.quality.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.careerform.monitoring.ExternalCallObserver;
import com.careerform.monitoring.ExternalCallObserver.Context;
import com.careerform.quality.QualityCollectionService.AiCall;
import com.careerform.quality.domain.QualityScope;

@Component
@ConditionalOnProperty(prefix = "career-form.quality", name = "enabled", havingValue = "true")
public final class QualityAiObserver implements ExternalCallObserver {
    @Override
    public void recorded(String provider, String operation, String outcome, long durationMs) {
        recorded(provider, operation, outcome, durationMs, Context.of(true, "UNKNOWN"));
    }

    @Override
    public void recorded(
        String provider,
        String operation,
        String outcome,
        long durationMs,
        Context context
    ) {
        if (!context.called()) { return; }
        if ((provider.equals("openai") || provider.equals("jev"))
            && (operation.equals("analysis") || operation.equals("interaction"))) {
            String version = context.modelVersion() != null && context.modelVersion().matches("[0-9a-f]{64}")
                ? context.modelVersion()
                : "UNKNOWN";
            QualityScope.current().ifPresent(scope -> scope.call(
                AiCall.of(provider, operation, outcome, durationMs, version)));
        }
    }
}
