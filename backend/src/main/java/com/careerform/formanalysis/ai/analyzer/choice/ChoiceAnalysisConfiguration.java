package com.careerform.formanalysis.ai.analyzer.choice;

import java.time.Duration;

import com.github.benmanes.caffeine.cache.Ticker;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;

import com.careerform.ai.policy.ChoiceAnswerCache;
import com.careerform.ai.policy.ConcurrencyLimitedChoiceModel;
import com.careerform.formanalysis.ai.config.AnalysisProviderConditions.UsesJev;

/** 범용 칸 분석 설정과 섹션 답 캐시를 만든다. 섹션 답 캐시는 운영 분석기에만 붙는다. */
@Configuration(proxyBeanMethods = false)
@Conditional(UsesJev.class)
public class ChoiceAnalysisConfiguration {

    @Bean
    public ChoiceAnswerCache sectionAnswerCache(
        @Value("${career-form.analysis.jev.section-cache.enabled:true}") boolean enabled,
        @Value("${career-form.analysis.jev.section-cache.max-sections:5000}") long maxSections,
        @Value("${career-form.analysis.jev.section-cache.ttl:7d}") Duration ttl,
        MeterRegistry registry
    ) {
        return new ChoiceAnswerCache(enabled, maxSections, ttl, registry, Ticker.systemTicker());
    }

    @Bean
    public ChoiceFieldSettings choiceFieldSettings(
        @Value("${career-form.analysis.jev.section-concurrency:3}") int sectionConcurrency,
        @Value("${career-form.analysis.jev.field-batch-size:5}") int fieldBatchSize,
        @Value("${career-form.analysis.jev.max-concurrent:10}") int maxConcurrent,
        @Value("${career-form.analysis.jev.timeout-ms:8000}") long permitTimeoutMs
    ) {
        return new ChoiceFieldSettings(sectionConcurrency, fieldBatchSize, ConcurrencyLimitedChoiceModel.permits(maxConcurrent),
            permitTimeoutMs);
    }
}
