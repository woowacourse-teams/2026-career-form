package com.careerform.evaluation.config;

import java.util.List;
import java.util.Map;

import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.careerform.ai.observation.ModelCallObserver;
import com.careerform.ai.openai.OpenAiDecisionClient;
import com.careerform.ai.openai.OpenAiDecisionModel;
import com.careerform.ai.openai.OpenAiTransport;
import com.careerform.ai.policy.RetryingChoiceModel;
import com.careerform.evaluation.service.EvaluationProviders.Provider;

/** 평가에서만 고를 수 있는 OpenAI Decisions API 연결. 켜고 키가 있을 때만 공급자를 낸다. 제품의 공급자 선택과는 무관하다. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProtectedEvaluation
public class OpenAiDecisionEvaluationConfiguration {

    @Bean
    public OpenAiDecisionEvaluation openAiDecisionEvaluation(
        @Value("${career-form.evaluation.openai-decisions.enabled:false}") boolean enabled,
        @Value("${career-form.evaluation.openai-decisions.api-key:}") String apiKey,
        @Value("${career-form.evaluation.openai-decisions.model:gpt-6-luna}") String model,
        @Value("${career-form.evaluation.openai-decisions.timeout-ms:8000}") int timeoutMs,
        @Value("${career-form.evaluation.openai-decisions.min-confidence:0.8}") double minConfidence,
        RetryRegistry retries,
        ModelCallObserver observer
    ) {
        if (!enabled || apiKey.isBlank()) {
            return new OpenAiDecisionEvaluation(List.of());
        }
        OpenAiTransport transport = OpenAiTransport.http(OpenAiDecisionClient.ENDPOINT, apiKey, timeoutMs);
        Retry retry = retries.retry(EvaluationConfiguration.EVALUATION_RETRY);
        OpenAiDecisionModel decision = new OpenAiDecisionModel(
            new OpenAiDecisionClient(transport, model, minConfidence, observer));
        Map<String, String> settings = Map.of("timeout-ms", String.valueOf(timeoutMs),
            "min-confidence", String.valueOf(minConfidence),
            "rate-limit-retries", String.valueOf(retry.getRetryConfig().getMaxAttempts() - 1));
        return new OpenAiDecisionEvaluation(List.of(
            Provider.of(OpenAiDecisionClient.PROVIDER, List.of(model), settings, List.of(),
                ignored -> new RetryingChoiceModel(decision, retry))));
    }

    /** 평가 공급자 목록에 더할 OpenAI Decisions 공급자. 꺼져 있거나 키가 없으면 비어 있다. */
    public record OpenAiDecisionEvaluation(List<Provider> providers) {
    }
}
