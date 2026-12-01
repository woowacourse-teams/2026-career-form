package com.careerform.formanalysis.config;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

public final class SelectedOpenAi implements Condition {
    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        AnalysisProviderSelection selected = AnalysisProviderSelection.from(context.getEnvironment());
        return selected.enabled() && selected.provider().equals("openai");
    }
}
