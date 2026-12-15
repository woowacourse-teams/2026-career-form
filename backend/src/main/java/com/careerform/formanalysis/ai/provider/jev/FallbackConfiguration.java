package com.careerform.formanalysis.ai.provider.jev;

import java.time.Duration;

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
import com.careerform.ai.policy.RetryPolicy;
import com.careerform.formanalysis.ai.config.AnalysisProviderConditions.UsesJev;

/**
 * JEV의 폴백 모델을 조립한다. {@code career-form.analysis.fallback.enabled=true}일 때만 켠다.
 * 켜면 비식별 구조가 Perplexity로 나가므로 데이터 정책을 확인한 환경에서만 켠다.
 */
@Configuration(proxyBeanMethods = false)
@Conditional(UsesJev.class)
@ConditionalOnProperty(prefix = "career-form.analysis.fallback", name = "enabled", havingValue = "true")
public class FallbackConfiguration {

    private static final Duration RETRY_DELAY = Duration.ofMillis(500);

    @Bean
    public DeciderFallbackModel deciderFallbackModel(
        @Value("${career-form.analysis.fallback.api-key:}") String apiKey,
        @Value("${career-form.analysis.fallback.model:pplx-decider-v1.3}") String model,
        @Value("${career-form.analysis.fallback.timeout-ms:3000}") int timeoutMs,
        @Value("${career-form.analysis.fallback.min-confidence:0.8}") double minConfidence,
        ObjectProvider<ModelCallObserver> observer
    ) {
        RetryPolicy retry = RetryPolicy.honorRetryAfter(RetryPolicy.fixed(1, RETRY_DELAY));
        DeciderClient client = new DeciderClient(DeciderTransport.http(apiKey, timeoutMs),
            new DeciderSettings(model, minConfidence, retry), Thread::sleep,
            observer.getIfAvailable(() -> ModelCallObserver.NONE));
        return new DeciderFallbackModel(new DeciderChoiceModel(client));
    }
}
