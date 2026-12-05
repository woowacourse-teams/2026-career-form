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
