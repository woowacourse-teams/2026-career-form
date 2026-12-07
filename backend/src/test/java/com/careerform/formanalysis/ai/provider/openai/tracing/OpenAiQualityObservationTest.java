package com.careerform.formanalysis.ai.provider.openai.tracing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;

import com.careerform.monitoring.ExternalCallMetrics;
import com.careerform.quality.service.QualityAiObserver;
import com.careerform.quality.service.QualityScope;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import tools.jackson.databind.ObjectMapper;
import com.careerform.ai.openai.OpenAiClient;

class OpenAiQualityObservationTest {
    @Test
    void observesSdkCallWithModelMetadataWithoutStoringModelText() {
        try (QualityScope scope = QualityScope.open()) {
            client().generate("synthetic prompt", new Input("synthetic"), Output.class);
            assertThat(scope.calls()).hasSize(1);
            assertThat(scope.calls().getFirst().modelVersion()).matches("[0-9a-f]{64}");
        }
    }

    @Test
    void doesNotCountFailureBeforeSdkCallAsAiInvocation() {
        try (QualityScope scope = QualityScope.open()) {
            assertThatThrownBy(() -> client().generate("synthetic", new UnserializableInput("synthetic"), Output.class))
                .isInstanceOf(RuntimeException.class);
            assertThat(scope.calls()).isEmpty();
        }
    }

    private OpenAiClient client() {
        ChatModel model = prompt -> new ChatResponse(List.of(new Generation(new AssistantMessage("{\"schemaVersion\":2}"))),
            ChatResponseMetadata.builder().model("gpt-synthetic").build());
        return OpenAiClients.of(ChatClient.builder(model), new ObjectMapper(), null,
            new ExternalCallMetrics(new SimpleMeterRegistry(), Optional.of(new QualityAiObserver())), null, "gpt-synthetic");
    }

    private record Input(String state) {}

    /** 요청 본문을 만드는 단계에서 실패해 SDK 호출 전에 끝나는 입력. */
    private record UnserializableInput(String state) {
        @Override
        public String state() {
            throw new IllegalArgumentException("synthetic serialization failure");
        }
    }
    private record Output(int schemaVersion) {}
}
