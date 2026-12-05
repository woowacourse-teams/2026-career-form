package com.careerform.formanalysis.ai.provider;

import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;

import com.careerform.ai.jev.JevCallTracing;
import com.careerform.ai.openai.OpenAiCallTracing;
import com.careerform.formanalysis.ai.config.AnalysisProviderConditions.UsesJev;
import com.careerform.formanalysis.ai.config.AnalysisProviderConditions.UsesOpenAi;
import com.careerform.formanalysis.ai.provider.jev.tracing.JevCallTracer;
import com.careerform.formanalysis.ai.provider.openai.tracing.OpenAiCallTracer;
import com.careerform.monitoring.tracing.LangSmithTraceRecorder;

/**
 * careerform-ai 스타터가 만드는 클라이언트에 폼 분석 추적을 붙인다. 무엇을 추적에 남겨도 되는지는 폼 분석 어휘를
 * 아는 이 앱만 정할 수 있어서, 스타터에는 훅 빈만 내준다.
 */
@Configuration(proxyBeanMethods = false)
public class ModelCallTracingConfiguration {

    @Bean
    @Conditional(UsesJev.class)
    public JevCallTracing jevCallTracing(
        @Value("${career-form.analysis.jev.model:jev-latest}") String model,
        @Value("${career-form.analysis.jev.min-confidence:0.8}") double minConfidence,
        @Value("${career-form.tracing.langsmith.enabled:false}") boolean tracingEnabled,
        Optional<LangSmithTraceRecorder> traces
    ) {
        return new JevCallTracer(traces.orElse(null), tracingEnabled, model, minConfidence);
    }

    @Bean
    @Conditional(UsesOpenAi.class)
    public OpenAiCallTracing openAiCallTracing(
        @Value("${spring.ai.openai.chat.model:}") String requestedModel,
        Optional<LangSmithTraceRecorder> traces
    ) {
        return new OpenAiCallTracer(traces.orElse(null), requestedModel);
    }
}
