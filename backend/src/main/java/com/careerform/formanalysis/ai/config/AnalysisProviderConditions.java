package com.careerform.formanalysis.ai.config;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

/** 모델 클라이언트 빈을 만들지 정하는 조건. 설정의 어느 공급자 이름이든 그 모델을 쓰면 참이다. */
public final class AnalysisProviderConditions {

    private AnalysisProviderConditions() {
    }

    public static final class UsesOpenAi implements Condition {

        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return AnalysisProviderSelection.from(context.getEnvironment()).uses("openai");
        }
    }

    public static final class UsesJev implements Condition {

        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return AnalysisProviderSelection.from(context.getEnvironment()).uses("jev");
        }
    }
}
