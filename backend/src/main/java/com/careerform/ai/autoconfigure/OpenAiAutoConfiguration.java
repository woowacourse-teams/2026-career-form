package com.careerform.ai.autoconfigure;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.observation.ObservationRegistry;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.observation.ChatModelObservationConvention;
import org.springframework.ai.model.chat.client.autoconfigure.ChatClientAutoConfiguration;
import org.springframework.ai.model.openai.autoconfigure.OpenAiChatAutoConfiguration;
import org.springframework.ai.model.openai.autoconfigure.OpenAiChatProperties;
import org.springframework.ai.model.openai.autoconfigure.OpenAiCommonProperties;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.http.okhttp.OpenAiHttpClientBuilderCustomizer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.convert.DurationStyle;
import org.springframework.context.annotation.Bean;
import tools.jackson.databind.ObjectMapper;

import com.careerform.ai.observation.ModelCallObserver;
import com.careerform.ai.openai.OpenAiCallTracing;
import com.careerform.ai.openai.OpenAiClient;
import com.careerform.ai.openai.OpenAiInteractionBudget;

/**
 * OpenAI 구조화 출력 클라이언트를 Spring AI 자동 구성 위에 조립한다. {@code career-form.ai.openai.enabled=true}일 때만 켠다.
 * 호출 기록({@link ModelCallObserver})과 추적({@link OpenAiCallTracing})은 서비스가 빈으로 내면 쓰고, 없으면 쓰지 않는다.
 */
@AutoConfiguration(after = {OpenAiChatAutoConfiguration.class, ChatClientAutoConfiguration.class})
@ConditionalOnProperty(prefix = "career-form.ai.openai", name = "enabled", havingValue = "true")
public class OpenAiAutoConfiguration {

    /** 상호작용 예산으로 만든 클라이언트의 빈 이름. */
    public static final String INTERACTION_CHAT_CLIENT = "interactionChatClient";

    /**
     * 상호작용 호출 예산. {@code career-form.ai.openai.interaction.timeout}(기본 8s)과
     * {@code career-form.ai.openai.interaction.max-retries}(기본 0)로 정한다.
     */
    @Bean
    @ConditionalOnMissingBean
    public OpenAiInteractionBudget openAiInteractionBudget(
        @Value("${career-form.ai.openai.interaction.timeout:8s}") String timeout,
        @Value("${career-form.ai.openai.interaction.max-retries:0}") int maxRetries
    ) {
        return new OpenAiInteractionBudget(DurationStyle.detectAndParse(timeout), maxRetries);
    }

    @Bean
    @ConditionalOnMissingBean
    public OpenAiClient openAiClient(
        ChatClient.Builder chatClientBuilder,
        ObjectMapper objectMapper,
        @Qualifier(INTERACTION_CHAT_CLIENT) ChatClient interactionChatClient,
        OpenAiInteractionBudget interactionBudget,
        ObjectProvider<ModelCallObserver> observer,
        ObjectProvider<OpenAiCallTracing> tracing
    ) {
        return new OpenAiClient(chatClientBuilder, objectMapper, interactionChatClient, interactionBudget,
            observer.getIfAvailable(() -> ModelCallObserver.NONE), tracing.getIfAvailable(() -> OpenAiCallTracing.NONE));
    }

    @Bean(INTERACTION_CHAT_CLIENT)
    @ConditionalOnMissingBean(name = INTERACTION_CHAT_CLIENT)
    public ChatClient interactionChatClient(
        OpenAiCommonProperties commonProperties,
        OpenAiChatProperties chatProperties,
        ToolCallingManager toolCallingManager,
        ObjectProvider<ObservationRegistry> observationRegistry,
        ObjectProvider<MeterRegistry> meterRegistry,
        ObjectProvider<ChatModelObservationConvention> observationConvention,
        ObjectProvider<OpenAiHttpClientBuilderCustomizer> httpClientCustomizers,
        OpenAiInteractionBudget interactionBudget
    ) {
        OpenAiChatProperties interactionProperties = copy(chatProperties);
        interactionProperties.setTimeout(interactionBudget.timeout());
        interactionProperties.setMaxRetries(interactionBudget.maxRetries());
        OpenAiChatModel interactionModel = new OpenAiChatAutoConfiguration()
            .openAiChatModel(
                commonProperties,
                interactionProperties,
                toolCallingManager,
                observationRegistry,
                meterRegistry,
                observationConvention,
                httpClientCustomizers
            );
        return ChatClient.create(interactionModel);
    }

    private static OpenAiChatProperties copy(OpenAiChatProperties source) {
        OpenAiChatProperties target = new OpenAiChatProperties();
        target.setBaseUrl(source.getBaseUrl());
        target.setApiKey(source.getApiKey());
        target.setCredential(source.getCredential());
        target.setMicrosoftDeploymentName(source.getMicrosoftDeploymentName());
        target.setDeploymentName(source.getDeploymentName());
        target.setMicrosoftFoundryServiceVersion(
            source.getMicrosoftFoundryServiceVersion()
        );
        target.setOrganizationId(source.getOrganizationId());
        target.setMicrosoftFoundry(source.isMicrosoftFoundry());
        target.setGitHubModels(source.isGitHubModels());
        target.setProxy(source.getProxy());
        target.setCustomHeaders(source.getCustomHeaders());
        target.setConnectionPoolMetricsEnabled(source.isConnectionPoolMetricsEnabled());
        target.setModel(source.getModel());
        target.setFrequencyPenalty(source.getFrequencyPenalty());
        target.setLogitBias(source.getLogitBias());
        target.setLogprobs(source.getLogprobs());
        target.setTopLogprobs(source.getTopLogprobs());
        target.setMaxTokens(source.getMaxTokens());
        target.setMaxCompletionTokens(source.getMaxCompletionTokens());
        target.setN(source.getN());
        target.setOutputModalities(source.getOutputModalities());
        target.setOutputAudio(source.getOutputAudio());
        target.setPresencePenalty(source.getPresencePenalty());
        target.setResponseFormat(source.getResponseFormat());
        target.setStreamOptions(source.getStreamOptions());
        target.setSeed(source.getSeed());
        target.setStop(source.getStop());
        target.setTemperature(source.getTemperature());
        target.setTopP(source.getTopP());
        target.setToolChoice(source.getToolChoice());
        target.setUser(source.getUser());
        target.setParallelToolCalls(source.getParallelToolCalls());
        target.setStore(source.getStore());
        target.setMetadata(source.getMetadata());
        target.setReasoningEffort(source.getReasoningEffort());
        target.setVerbosity(source.getVerbosity());
        target.setServiceTier(source.getServiceTier());
        target.setPromptCacheKey(source.getPromptCacheKey());
        target.setExtraBody(source.getExtraBody());
        return target;
    }
}
