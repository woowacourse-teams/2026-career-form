package com.careerform.formanalysis.config;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;

import com.careerform.formanalysis.config.InteractionProviderConditions.JevClient;
import com.careerform.formanalysis.application.port.model.ChoiceModel;
import com.careerform.formanalysis.domain.SectionCategories;
import com.careerform.formanalysis.domain.SupportedProfileFields;
import com.careerform.formanalysis.infrastructure.ai.ChoiceFieldResolver;
import com.careerform.formanalysis.infrastructure.ai.SectionAnswerCache;
import com.github.benmanes.caffeine.cache.Ticker;

import io.micrometer.core.instrument.MeterRegistry;

/** 범용 분석기와 섹션 답 캐시를 조립한다. 섹션 답 캐시는 운영 분석기에만 붙는다. */
@Configuration(proxyBeanMethods = false)
@Conditional(JevClient.class)
public class ChoiceAnalysisConfiguration {

    @Bean
    public SectionAnswerCache sectionAnswerCache(
        @Value("${career-form.analysis.jev.section-cache.enabled:true}") boolean enabled,
        @Value("${career-form.analysis.jev.section-cache.max-sections:5000}") long maxSections,
        @Value("${career-form.analysis.jev.section-cache.ttl:7d}") Duration ttl,
        MeterRegistry registry
    ) {
        return new SectionAnswerCache(enabled, maxSections, ttl, registry, Ticker.systemTicker());
    }

    @Bean
    public ChoiceFieldResolver choiceFieldResolver(
        ChoiceModel client,
        SupportedProfileFields fields,
        SectionCategories categories,
        @Value("${career-form.analysis.jev.section-concurrency:3}") int sectionConcurrency,
        @Value("${career-form.analysis.jev.field-batch-size:5}") int fieldBatchSize,
        @Value("${career-form.analysis.jev.max-concurrent:10}") int maxConcurrent,
        @Value("${career-form.analysis.jev.timeout-ms:8000}") long permitTimeoutMs,
        SectionAnswerCache answerCache
    ) {
        return new ChoiceFieldResolver(client, fields, categories, sectionConcurrency, fieldBatchSize,
            ChoiceFieldResolver.permits(maxConcurrent), permitTimeoutMs, answerCache);
    }
}
