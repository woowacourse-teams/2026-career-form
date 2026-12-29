package com.careerform.formanalysis.ai.config;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import com.careerform.formanalysis.ai.analyzer.RoleRoutedInteractionAnalyzer;
import com.careerform.formanalysis.ai.provider.AnalysisProvider;
import com.careerform.formanalysis.ai.provider.AnalysisProviderRegistry;
import com.careerform.formanalysis.generic.field.application.port.FieldAnalyzer;
import com.careerform.formanalysis.generic.interaction.application.port.InteractionAnalyzer;
import com.careerform.formanalysis.generic.section.application.port.SectionAnalyzer;

/**
 * 설정에 적힌 모델 이름으로 등록부에서 분석 구현을 골라 서비스가 쓸 빈 하나씩을 만든다.
 * 분석이 꺼져 있거나 그 모델이 해당 분석을 제공하지 않으면 빈을 만들지 않는다(서비스는 사용 불가로 답한다).
 * 버튼·선택지 결정은 분석이 켜져 있는데 모델을 찾지 못하면 시작하지 않는다.
 */
@Configuration(proxyBeanMethods = false)
public class AnalysisProviderConfiguration {

    private static final Logger log = LoggerFactory.getLogger(AnalysisProviderConfiguration.class);

    @Bean
    public AnalysisProviderSelection analysisProviderSelection(Environment environment) {
        return AnalysisProviderSelection.from(environment);
    }

    @Bean
    public AnalysisProviderRegistry analysisProviderRegistry(List<AnalysisProvider> providers) {
        return new AnalysisProviderRegistry(providers);
    }

    @Bean
    public SectionAnalyzer sectionAnalyzer(AnalysisProviderSelection selection, AnalysisProviderRegistry registry) {
        if (!selection.enabled()) {
            return null;
        }
        return registry.section(selection.sectionProvider()).orElseGet(() -> unavailable("section", selection.sectionProvider()));
    }

    @Bean
    public FieldAnalyzer fieldAnalyzer(AnalysisProviderSelection selection, AnalysisProviderRegistry registry) {
        if (!selection.enabled()) {
            return null;
        }
        return registry.field(selection.fieldProvider()).orElseGet(() -> unavailable("field", selection.fieldProvider()));
    }

    @Bean
    public InteractionAnalyzer interactionAnalyzer(AnalysisProviderSelection selection, AnalysisProviderRegistry registry) {
        if (!selection.enabled()) {
            return null;
        }
        if (selection.splitInteractions()) {
            return new RoleRoutedInteractionAnalyzer(selection, registry);
        }
        return registry.interaction(selection.provider())
            .orElseThrow(() -> new IllegalStateException("Incomplete or mixed analysis provider configuration"));
    }

    private static <T> T unavailable(String analysis, String provider) {
        log.info("ANALYZER_UNAVAILABLE analysis={} provider={}", analysis, provider);
        return null;
    }
}
