package com.careerform.formanalysis.infrastructure.ai.openai.client;

import com.careerform.monitoring.ExternalCallMetrics;
import com.careerform.monitoring.tracing.LangSmithTraceRecorder;
import java.util.Optional;
import org.springframework.ai.chat.client.ChatClient;
import tools.jackson.databind.ObjectMapper;

/** 테스트에서 OpenAI 클라이언트를 만든다. 없는 의존성은 null로 넘긴다. */
public final class OpenAiClients {
    private OpenAiClients() {
    }

    public static OpenAiClient of(ChatClient.Builder chatClientBuilder, ObjectMapper objectMapper) {
        return of(chatClientBuilder, objectMapper, null, null, null, "");
    }

    public static OpenAiClient of(
        ChatClient.Builder chatClientBuilder,
        ObjectMapper objectMapper,
        ChatClient interactionChatClient,
        ExternalCallMetrics metrics,
        LangSmithTraceRecorder traces,
        String requestedModel
    ) {
        return new OpenAiClient(chatClientBuilder, objectMapper, interactionChatClient, Optional.ofNullable(metrics),
            Optional.ofNullable(traces), requestedModel, Optional.empty());
    }
}
