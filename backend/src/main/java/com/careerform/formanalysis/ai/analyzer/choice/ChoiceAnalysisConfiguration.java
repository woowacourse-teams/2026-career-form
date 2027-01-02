package com.careerform.formanalysis.ai.analyzer.choice;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;

import com.careerform.formanalysis.ai.config.AnalysisProviderConditions.UsesJev;

/** 범용 칸 분석 설정을 만든다. */
@Configuration(proxyBeanMethods = false)
@Conditional(UsesJev.class)
public class ChoiceAnalysisConfiguration {

    /**
     * 범용 분석 설정. 요청별 전체 시한은 모델 호출 하나가 가장 오래 걸릴 때보다 짧으면 거부한다.
     * 가장 느린 호출은 JEV 응답 제한이고, 폴백을 켜면 폴백 모델의 응답 제한을 더한다.
     */
    @Bean
    public ChoiceAnalysisSettings choiceAnalysisSettings(
        @Value("${career-form.analysis.jev.section-concurrency:3}") int sectionConcurrency,
        @Value("${career-form.analysis.jev.field-batch-size:5}") int fieldBatchSize,
        @Value("${career-form.analysis.deadline.section:7s}") Duration sectionDeadline,
        @Value("${career-form.analysis.deadline.interaction:7s}") Duration interactionDeadline,
        @Value("${career-form.analysis.deadline.fields:15s}") Duration fieldsDeadline,
        @Value("${career-form.analysis.jev.timeout-ms:2000}") long jevTimeoutMs,
        @Value("${career-form.analysis.fallback.enabled:false}") boolean fallbackEnabled,
        @Value("${career-form.analysis.fallback.timeout-ms:3000}") long fallbackTimeoutMs
    ) {
        Duration slowestCall = Duration.ofMillis(jevTimeoutMs + (fallbackEnabled ? fallbackTimeoutMs : 0));
        return new ChoiceAnalysisSettings(sectionConcurrency, fieldBatchSize,
            TimeBudget.covering(sectionDeadline, slowestCall),
            TimeBudget.covering(interactionDeadline, slowestCall),
            TimeBudget.covering(fieldsDeadline, slowestCall));
    }
}
