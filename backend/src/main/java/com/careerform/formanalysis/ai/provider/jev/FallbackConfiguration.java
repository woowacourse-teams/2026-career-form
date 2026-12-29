package com.careerform.formanalysis.ai.provider.jev;

import io.github.resilience4j.common.retry.configuration.RetryConfigCustomizer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;

import com.careerform.ai.observation.ModelCallObserver;
import com.careerform.ai.perplexity.DeciderChoiceModel;
import com.careerform.ai.perplexity.DeciderClient;
import com.careerform.ai.perplexity.DeciderSettings;
import com.careerform.ai.perplexity.DeciderTransport;
import com.careerform.formanalysis.ai.config.AnalysisProviderConditions.UsesJev;

/**
 * JEV의 폴백 모델을 조립한다. {@code career-form.analysis.fallback.enabled=true}일 때만 켠다.
 * 켜면 비식별 구조가 Perplexity로 나가므로 데이터 정책을 확인한 환경에서만 켠다.
 */
@Configuration(proxyBeanMethods = false)
@Conditional(UsesJev.class)
@ConditionalOnProperty(prefix = "career-form.analysis.fallback", name = "enabled", havingValue = "true")
public class FallbackConfiguration {

    /** 첫 시도와 재시도 1번. */
    private static final int ATTEMPTS_WITH_FALLBACK = 2;

    @Bean
    public DeciderFallbackModel deciderFallbackModel(
        @Value("${career-form.analysis.fallback.api-key:}") String apiKey,
        @Value("${career-form.analysis.fallback.model:pplx-decider-v1.3}") String model,
        @Value("${career-form.analysis.fallback.timeout-ms:3000}") int timeoutMs,
        @Value("${career-form.analysis.fallback.min-confidence:0.8}") double minConfidence,
        ObjectProvider<ModelCallObserver> observer
    ) {
        DeciderClient client = new DeciderClient(DeciderTransport.http(apiKey, timeoutMs),
            new DeciderSettings(model, minConfidence), observer.getIfAvailable(() -> ModelCallObserver.NONE));
        return new DeciderFallbackModel(new DeciderChoiceModel(client));
    }

    /** 폴백이 있으면 JEV에 한 번만 다시 보낸다. 더 버티는 것보다 폴백 모델에 넘기는 편이 빠르다. */
    @Bean
    public RetryConfigCustomizer jevRetriesOnceWithFallback() {
        return RetryConfigCustomizer.of(JevCircuitModel.CIRCUIT, retry -> retry.maxAttempts(ATTEMPTS_WITH_FALLBACK));
    }
}
