package com.careerform.formanalysis.ai.provider.openai;

import java.util.Optional;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ObjectMapper;

import com.careerform.ai.observation.ModelCallObserver;
import com.careerform.ai.openai.OpenAiClient;
import com.careerform.formanalysis.ai.config.AnalysisProviderConditions.UsesOpenAi;
import com.careerform.formanalysis.ai.provider.openai.tracing.OpenAiCallTracer;
import com.careerform.monitoring.tracing.LangSmithTraceRecorder;

/** OpenAI 구조화 출력 클라이언트를 Spring AI 클라이언트, 호출 기록, 폼 분석 추적으로 조립한다. */
@Configuration(proxyBeanMethods = false)
@Conditional(UsesOpenAi.class)
public class OpenAiClientConfiguration {

    @Bean
    public OpenAiClient openAiClient(
        ChatClient.Builder chatClientBuilder,
        ObjectMapper objectMapper,
        @Qualifier(OpenAiInteractionChatClientConfiguration.INTERACTION_CHAT_CLIENT) ChatClient interactionChatClient,
        ModelCallObserver observer,
        Optional<LangSmithTraceRecorder> traces,
        @Value("${spring.ai.openai.chat.model:}") String requestedModel
    ) {
        return new OpenAiClient(chatClientBuilder, objectMapper, interactionChatClient, observer,
            new OpenAiCallTracer(traces.orElse(null), requestedModel));
    }
}
