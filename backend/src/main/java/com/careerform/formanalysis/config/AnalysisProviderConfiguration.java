package com.careerform.formanalysis.config;

import java.util.Map;

import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import com.careerform.formanalysis.application.port.ActionResolver;
import com.careerform.formanalysis.application.port.FieldMappingResolver;
import com.careerform.formanalysis.application.port.InteractionDecisionProvider;
import com.careerform.formanalysis.infrastructure.ai.SearchRoutedInteractionDecisionProvider;

@Configuration(proxyBeanMethods = false)
public class AnalysisProviderConfiguration {
    @Bean
    public AnalysisProviderSelection analysisProviderSelection(Environment environment) {
        return AnalysisProviderSelection.from(environment);
    }

    @Bean
    public SmartInitializingSingleton analysisProviderContract(Environment environment, ApplicationContext context) {
        return () -> {
            AnalysisProviderSelection selected = AnalysisProviderSelection.from(environment);
            if (!selected.enabled()) return;
            for (Class<?> port : new Class<?>[] {FieldMappingResolver.class, ActionResolver.class, InteractionDecisionProvider.class}) {
                Map<String, ?> beans = context.getBeansOfType(port);
                if (beans.size() != 1 ||
                    beans.values().stream().anyMatch(bean -> port == InteractionDecisionProvider.class && selected.splitInteractions()
                        ? !(bean instanceof SearchRoutedInteractionDecisionProvider)
                        : !bean.getClass().getPackageName().contains(".ai." + selected.provider() + ".")))
                    throw new IllegalStateException("Incomplete or mixed analysis provider configuration");
            }
        };
    }
}
