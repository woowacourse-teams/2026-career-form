package com.careerform.evaluation.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.careerform.evaluation.config.EvaluationConfiguration;
import com.careerform.evaluation.config.OpenAiDecisionEvaluationConfiguration;
import com.careerform.evaluation.config.OpenAiDecisionEvaluationConfiguration.OpenAiDecisionEvaluation;
import com.careerform.evaluation.config.PerplexityEvaluationConfiguration;
import com.careerform.evaluation.config.PerplexityEvaluationConfiguration.PerplexityEvaluation;
import com.careerform.evaluation.dto.request.ProviderRegistrationRequest;
import com.careerform.evaluation.repository.InMemoryProviderRegistrationStore;
import com.careerform.ai.jev.JevChoiceModel;
import com.careerform.ai.observation.ModelCallObserver;
import com.careerform.ai.openai.OpenAiChoiceModel;
import com.careerform.ai.openai.OpenAiTransport;
import com.careerform.ai.openai.OpenAiChoiceSettings;
import com.careerform.formanalysis.ai.provider.openai.OpenAiChoicePrompt;
import com.careerform.formanalysis.ai.provider.jev.tracing.JevClients;

@DisplayName("평가 공급자 목록 조립")
class EvaluationProvidersConfigurationTest {

    /** 실행 기록에 남는 횟수는 2번이지만 테스트에서 실제로 다시 보내지는 않는다. */
    private static final io.github.resilience4j.retry.RetryRegistry RETRIES =
        io.github.resilience4j.retry.RetryRegistry.of(io.github.resilience4j.retry.RetryConfig.custom()
            .maxAttempts(3).retryOnException(failure -> false).build());

    private final EvaluationConfiguration configuration = new EvaluationConfiguration();
    private final JevChoiceModel jev = new JevChoiceModel(JevClients.of("synthetic-key", "jev-latest", 8000, 0.8, true));

    private final InMemoryProviderRegistrationStore registered = new InMemoryProviderRegistrationStore();
    private final ProviderRegistry registry = new ProviderRegistry(registered,
        new EndpointPolicy(ProviderKeys.empty(), true, host -> List.of(java.net.InetAddress.getByName("127.0.0.1"))),
        ProviderKeys.empty(), java.time.Clock.systemUTC(), OpenAiTransport::http,
        com.careerform.ai.observation.ModelCallObserver.NONE, RETRIES.retry("evaluation"));

    private EvaluationProviders providers(Optional<JevChoiceModel> jev, boolean openAiEnabled, String key) {
        return providers(jev, openAiEnabled, key, perplexity(false, ""));
    }

    private EvaluationProviders providers(
        Optional<JevChoiceModel> jev,
        boolean openAiEnabled,
        String key,
        PerplexityEvaluation perplexity
    ) {
        return configuration.evaluationProviders(jev, perplexity, decisions(false, ""), registry, 8000,
            openAiEnabled, key,
            List.of("gpt-6-luna", "gpt-5.6-luna"), "none", 30000, 0.8, RETRIES,
            com.careerform.ai.observation.ModelCallObserver.NONE);
    }

    private static OpenAiDecisionEvaluation decisions(boolean enabled, String key) {
        return new OpenAiDecisionEvaluationConfiguration().openAiDecisionEvaluation(enabled, key, "gpt-6-luna", 8000,
            0.8, RETRIES, ModelCallObserver.NONE);
    }

    private static PerplexityEvaluation perplexity(boolean enabled, String key) {
        return new PerplexityEvaluationConfiguration().perplexityEvaluation(enabled, key,
            List.of("pplx-decider-v1.3", "pplx-decider-flash-v1.3"), 8000, 0.8, RETRIES, ModelCallObserver.NONE);
    }

    @Test
    @DisplayName("화면에서 등록한 공급자는 저장 즉시 서버 설정 공급자 뒤에 붙는다")
    void appendsRegisteredProviders() {
        EvaluationProviders providers = providers(Optional.of(jev), true, "synthetic-openai-key");

        registry.save(new ProviderRegistrationRequest("gemma", "http://host.docker.internal:11434/v1", null,
            List.of("gemma-4-26b"), OpenAiChoiceSettings.ResponseFormat.JSON_OBJECT, null, 30000, 0.8), "tester");

        assertThat(providers.all()).extracting(EvaluationProviders.Provider::name).containsExactly("jev", "openai", "gemma");
    }

    @Test
    @DisplayName("JEV가 기본 공급자이고, OpenAI는 평가 설정을 켜고 키가 있을 때 모델 목록·설정·시스템 문구와 함께 들어간다")
    void registersJevThenOpenAi() {
        EvaluationProviders providers = providers(Optional.of(jev), true, "synthetic-openai-key");

        assertThat(providers.all()).extracting(EvaluationProviders.Provider::name).containsExactly("jev", "openai");
        assertThat(providers.defaultProvider()).get().extracting(EvaluationProviders.Provider::name).isEqualTo("jev");
        EvaluationProviders.Provider jevProvider = providers.find("jev").orElseThrow();
        assertThat(jevProvider.models()).containsExactly("jev-latest");
        assertThat(jevProvider.settings()).containsEntry("timeout-ms", "8000").containsEntry("rate-limit-retries", "2");
        assertThat(jevProvider.model().apply("jev-latest").provider()).isEqualTo(jev.provider());
        assertThat(jevProvider.model().apply("jev-latest").model()).isEqualTo(jev.model());
        EvaluationProviders.Provider openAi = providers.find("openai").orElseThrow();
        assertThat(openAi.defaultModel()).isEqualTo("gpt-6-luna");
        assertThat(openAi.settings()).containsEntry("reasoning-effort", "none").containsEntry("timeout-ms", "30000")
            .containsEntry("min-confidence", "0.8");
        assertThat(openAi.promptSources()).singleElement()
            .satisfies(source -> assertThat(source.promptParts()).containsEntry("system", OpenAiChoicePrompt.SYSTEM_PROMPT));
        assertThat(openAi.model().apply("gpt-5.6-luna").model()).isEqualTo("gpt-5.6-luna");
        assertThat(openAi.model().apply("gpt-6-luna").provider()).isEqualTo("openai");
    }

    @Test
    @DisplayName("OpenAI는 평가 설정이 꺼져 있거나 키가 없으면 목록에 없고, JEV 연결이 없으면 OpenAI가 기본이다")
    void openAiNeedsOptInAndKey() {
        assertThat(providers(Optional.of(jev), false, "synthetic-openai-key").all())
            .extracting(EvaluationProviders.Provider::name).containsExactly("jev");
        assertThat(providers(Optional.of(jev), true, " ").all())
            .extracting(EvaluationProviders.Provider::name).containsExactly("jev");
        assertThat(providers(Optional.empty(), true, "synthetic-openai-key").defaultProvider()).get()
            .extracting(EvaluationProviders.Provider::name).isEqualTo("openai");
    }

    @Test
    @DisplayName("Perplexity는 켜고 키가 있을 때 두 모델과 설정을 갖고 OpenAI 뒤에 들어가며 기본 공급자는 JEV 그대로다")
    void registersPerplexity() {
        EvaluationProviders providers =
            providers(Optional.of(jev), true, "synthetic-openai-key", perplexity(true, "synthetic-perplexity-key"));

        assertThat(providers.all()).extracting(EvaluationProviders.Provider::name)
            .containsExactly("jev", "openai", "perplexity");
        assertThat(providers.defaultProvider()).get().extracting(EvaluationProviders.Provider::name).isEqualTo("jev");
        EvaluationProviders.Provider decider = providers.find("perplexity").orElseThrow();
        assertThat(decider.models()).containsExactly("pplx-decider-v1.3", "pplx-decider-flash-v1.3");
        assertThat(decider.settings()).containsEntry("timeout-ms", "8000").containsEntry("min-confidence", "0.8")
            .containsEntry("rate-limit-retries", "2");
        assertThat(decider.model().apply("pplx-decider-flash-v1.3").model()).isEqualTo("pplx-decider-flash-v1.3");
        assertThat(decider.model().apply("pplx-decider-v1.3").provider()).isEqualTo("perplexity");
    }

    @Test
    @DisplayName("Perplexity는 꺼져 있거나 키가 없으면 목록에 없다")
    void perplexityNeedsOptInAndKey() {
        assertThat(perplexity(false, "synthetic-perplexity-key").providers()).isEmpty();
        assertThat(perplexity(true, " ").providers()).isEmpty();
    }

    @Test
    @DisplayName("OpenAI Decisions는 켜고 키가 있을 때만 기존 OpenAI와 다른 이름으로 등록한다")
    void openAiDecisionsNeedsOptInAndKey() {
        assertThat(decisions(true, "synthetic-openai-key").providers()).singleElement().satisfies(provider -> {
            assertThat(provider.name()).isEqualTo("openai-decisions");
            assertThat(provider.models()).containsExactly("gpt-6-luna");
        });
        assertThat(decisions(false, "synthetic-openai-key").providers()).isEmpty();
        assertThat(decisions(true, " ").providers()).isEmpty();
    }
}
