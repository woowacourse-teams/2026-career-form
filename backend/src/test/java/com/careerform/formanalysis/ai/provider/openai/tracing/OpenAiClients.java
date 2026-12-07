package com.careerform.formanalysis.ai.provider.openai.tracing;

import java.time.Duration;
import java.util.Optional;

import org.springframework.ai.chat.client.ChatClient;
import tools.jackson.databind.ObjectMapper;

import com.careerform.ai.openai.OpenAiClient;
import com.careerform.ai.openai.OpenAiInteractionBudget;
import com.careerform.formanalysis.ai.provider.ModelCallMetricsObserver;
import com.careerform.monitoring.ExternalCallMetrics;
import com.careerform.monitoring.tracing.LangSmithTraceRecorder;

/** 테스트에서 운영과 같은 호출 기록·추적 구현을 붙인 OpenAI 클라이언트를 만든다. 없는 의존성은 null로 넘긴다. */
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
        ModelCallMetricsObserver observer = new ModelCallMetricsObserver(Optional.ofNullable(metrics), Optional.empty());
        return new OpenAiClient(chatClientBuilder, objectMapper, interactionChatClient,
            new OpenAiInteractionBudget(Duration.ofSeconds(8), 0), observer,
            new OpenAiCallTracer(traces, requestedModel));
    }
}
