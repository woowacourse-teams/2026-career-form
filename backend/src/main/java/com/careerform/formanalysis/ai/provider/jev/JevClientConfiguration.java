package com.careerform.formanalysis.ai.provider.jev;

import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;

import com.careerform.ai.jev.JevChoiceModel;
import com.careerform.ai.jev.JevClient;
import com.careerform.ai.jev.JevSettings;
import com.careerform.ai.observation.ModelCallObserver;
import com.careerform.formanalysis.ai.config.AnalysisProviderConditions.UsesJev;
import com.careerform.formanalysis.ai.provider.jev.tracing.JevCallTracer;
import com.careerform.monitoring.tracing.LangSmithTraceRecorder;

/** JEV 클라이언트와 선택 모델 포트를 설정값, 호출 기록, 폼 분석 추적으로 조립한다. */
@Configuration(proxyBeanMethods = false)
@Conditional(UsesJev.class)
public class JevClientConfiguration {

    @Bean
    public JevClient jevClient(
        @Value("${career-form.analysis.jev.api-key:}") String apiKey,
        @Value("${career-form.analysis.jev.model:jev-latest}") String model,
        @Value("${career-form.analysis.jev.timeout-ms:8000}") int timeoutMs,
        @Value("${career-form.analysis.jev.min-confidence:0.8}") double minConfidence,
        @Value("${career-form.analysis.jev.data-policy-reviewed:false}") boolean dataPolicyReviewed,
        @Value("${career-form.analysis.jev.rate-limit-retries:2}") int rateLimitRetries,
        @Value("${career-form.tracing.langsmith.enabled:false}") boolean tracingEnabled,
        ModelCallObserver observer,
        Optional<LangSmithTraceRecorder> traces
    ) {
        JevSettings settings = new JevSettings(apiKey, model, timeoutMs, minConfidence, dataPolicyReviewed,
            rateLimitRetries);
        JevCallTracer tracing = new JevCallTracer(traces.orElse(null), tracingEnabled, model, minConfidence);
        return new JevClient(settings, observer, tracing);
    }

    @Bean
    public JevChoiceModel jevChoiceModel(JevClient client) {
        return new JevChoiceModel(client);
    }
}
