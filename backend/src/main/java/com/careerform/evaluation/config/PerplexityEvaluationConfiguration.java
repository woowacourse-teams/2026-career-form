package com.careerform.evaluation.config;

import java.util.List;
import java.util.Map;

import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.careerform.ai.observation.ModelCallObserver;
import com.careerform.ai.perplexity.DeciderChoiceModel;
import com.careerform.ai.perplexity.DeciderClient;
import com.careerform.ai.perplexity.DeciderSettings;
import com.careerform.ai.perplexity.DeciderTransport;
import com.careerform.ai.policy.RetryingChoiceModel;
import com.careerform.evaluation.service.EvaluationProviders.Provider;

/** 평가에서만 고를 수 있는 Perplexity Decider 연결. 켜고 키가 있을 때만 공급자를 낸다. 제품의 공급자 선택과는 무관하다. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProtectedEvaluation
public class PerplexityEvaluationConfiguration {

    @Bean
    public PerplexityEvaluation perplexityEvaluation(
        @Value("${career-form.evaluation.perplexity.enabled:false}") boolean enabled,
        @Value("${career-form.evaluation.perplexity.api-key:}") String apiKey,
        @Value("${career-form.evaluation.perplexity.models:pplx-decider-v1.3}") List<String> models,
        @Value("${career-form.evaluation.perplexity.timeout-ms:8000}") int timeoutMs,
        @Value("${career-form.evaluation.perplexity.min-confidence:0.8}") double minConfidence,
        RetryRegistry retries,
        ModelCallObserver observer
    ) {
        if (!enabled || apiKey.isBlank()) {
            return new PerplexityEvaluation(List.of());
        }
        Retry retry = retries.retry(EvaluationConfiguration.EVALUATION_RETRY);
        DeciderChoiceModel base = new DeciderChoiceModel(new DeciderClient(DeciderTransport.http(apiKey, timeoutMs),
            new DeciderSettings(models.getFirst(), minConfidence), observer));
        Map<String, String> settings = Map.of("timeout-ms", String.valueOf(timeoutMs),
            "min-confidence", String.valueOf(minConfidence),
            "rate-limit-retries", String.valueOf(retry.getRetryConfig().getMaxAttempts() - 1));
        return new PerplexityEvaluation(
            List.of(Provider.of(DeciderClient.PROVIDER, models, settings, List.of(),
                name -> new RetryingChoiceModel(base.withModel(name), retry))));
    }

    /** 평가 공급자 목록에 더할 Perplexity 공급자. 꺼져 있거나 키가 없으면 비어 있다. */
    public record PerplexityEvaluation(List<Provider> providers) {
    }
}
