package com.careerform.formanalysis.ai.provider.openai.tracing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import com.careerform.formanalysis.generic.interaction.application.port.InteractionAnalyzer;
import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest;
import com.careerform.ai.model.AnalysisFailedException;
import com.careerform.formanalysis.ai.analyzer.structured.StructuredInteractionAnalyzer;
import com.careerform.monitoring.tracing.LangSmithTraceRecorder;
import tools.jackson.databind.json.JsonMapper;
import com.careerform.ai.openai.OpenAiClient;

class OpenAiTracingTest {
    private static final String SECRET = "SYNTHETIC_PRIVATE_8421";

    @Test
    void arbitraryPromptOrUnknownInputIsMetadataOnly() {
        var recorder = recorder();
        client(prompt -> response("{\"schemaVersion\":2,\"selections\":[],\"abstentions\":[]}"), recorder)
            .generate(SECRET, Map.of("text", SECRET), StructuredInteractionAnalyzer.ProviderOutput.class);
        var inputs = mapCaptor();
        verify(recorder).begin(anyString(), anyString(), anyString(), inputs.capture());
        assertThat(inputs.getValue()).containsEntry("projection", "UNSUPPORTED_INPUT");
        assertThat(inputs.getValue().toString()).doesNotContain(SECRET);
    }

    @Test
    void interactionUsesAliasedDecisionsAndFiniteStructureWithoutInventingUsage() {
        var recorder = recorder();
        var input = new InteractionAnalyzer.Batch(2, List.of(new InteractionAnalyzer.Decision(
            SECRET, InteractionDecisionRequest.Role.SEARCH_QUERY_INPUT, "education.university.schoolName",
            List.of(new InteractionAnalyzer.Candidate(SECRET + "-candidate", InteractionDecisionRequest.Element.INPUT,
                InteractionDecisionRequest.Control.SEARCH, InteractionDecisionRequest.Visibility.VISIBLE, false, false, false,
                InteractionDecisionRequest.RelationToTarget.DIALOG_CONTROL,
                List.of(new InteractionAnalyzer.SemanticLabel("label", "school name; search")), false)))));
        StructuredInteractionAnalyzer analyzer = new StructuredInteractionAnalyzer(client(prompt -> response("""
            {"schemaVersion":2,"selections":[],"abstentions":[{"decisionId":"SYNTHETIC_PRIVATE_8421","role":"SEARCH_QUERY_INPUT"}]}
            """), recorder));
        analyzer.decide(input);
        var inputs = mapCaptor();
        var outputs = mapCaptor();
        verify(recorder).begin(eq("openai"), eq("INTERACTION"), eq("approved-model"), inputs.capture());
        verify(recorder).complete(any(), outputs.capture(), eq(Map.of()), isNull(), isNull());
        assertThat(inputs.getValue().toString()).contains("school name; search", "decision_0").doesNotContain(SECRET);
        assertThat(outputs.getValue().toString()).contains("decision_0").doesNotContain(SECRET);
    }

    @Test
    void invalidResponseAndFailureMetadataNeverExportProviderText() {
        var recorder = recorder();
        assertThatThrownBy(() -> client(prompt -> response("{" + SECRET), recorder).generate(
            "synthetic", Map.of(), StructuredInteractionAnalyzer.ProviderOutput.class)).isInstanceOf(AnalysisFailedException.class);
        verify(recorder).complete(any(), eq(Map.of()), eq(Map.of()), eq("INVALID_RESPONSE_DATA"), isNull());
    }

    private static LangSmithTraceRecorder recorder() {
        var recorder = mock(LangSmithTraceRecorder.class);
        when(recorder.begin(anyString(), anyString(), anyString(), anyMap())).thenReturn(mock(LangSmithTraceRecorder.Trace.class));
        return recorder;
    }

    private static OpenAiClient client(ChatModel model, LangSmithTraceRecorder recorder) {
        return OpenAiClients.of(ChatClient.builder(model), JsonMapper.builder().build(), null, null, recorder, "approved-model");
    }

    private static ChatResponse response(String text) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(text))),
            ChatResponseMetadata.builder().model(SECRET).build());
    }

    private static ArgumentCaptor<Map<String, Object>> mapCaptor() {
        return ArgumentCaptor.captor();
    }
}
