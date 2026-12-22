package com.careerform.formanalysis.ai.analyzer.choice;

import java.time.Duration;

import com.github.benmanes.caffeine.cache.Ticker;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;

import com.careerform.formanalysis.ai.config.AnalysisProviderConditions.UsesJev;

/**
 * 범용 칸 분석 설정과 섹션 답 캐시를 만든다. 섹션 답 캐시는 운영 분석기에만 붙는다.
 * 범용 칸 분석은 섹션 하나를 답 캐시의 한 묶음으로 쓰고, 모든 질문에 답을 받은 섹션만 넣는다.
 * 같은 섹션이 처음에 동시에 오면 각자 공급자를 부른다.
 */
@Configuration(proxyBeanMethods = false)
@Conditional(UsesJev.class)
public class ChoiceAnalysisConfiguration {

    /** 섹션 답 캐시의 적중·실패 카운터 이름. 대시보드가 이 이름을 본다. */
    public static final String SECTION_CACHE_METRIC = "career.form.analysis.section.cache";

    @Bean
    public ChoiceAnswerCache sectionAnswerCache(
        @Value("${career-form.analysis.jev.section-cache.enabled:true}") boolean enabled,
        @Value("${career-form.analysis.jev.section-cache.max-sections:5000}") long maxSections,
        @Value("${career-form.analysis.jev.section-cache.ttl:7d}") Duration ttl,
        MeterRegistry registry
    ) {
        return new ChoiceAnswerCache(enabled, maxSections, ttl, registry, SECTION_CACHE_METRIC, Ticker.systemTicker());
    }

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
