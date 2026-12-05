package com.careerform.formanalysis.ai.analyzer.structured;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.careerform.formanalysis.ai.analyzer.structured.StructuredInteractionAnalyzer;
import com.careerform.formanalysis.ai.model.StructuredOutputModel;
import com.careerform.formanalysis.generic.interaction.application.port.InteractionAnalyzer;
import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest.Role;
import com.careerform.formanalysis.common.exception.AnalysisFailedException;
import com.careerform.formanalysis.ai.provider.openai.client.OpenAiClient;

class StructuredInteractionAnalyzerTest {
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"SEARCH_RESULT_CONTAINER", "SEARCH_RESULT_ITEM", "SEARCH_RESULT_ACTION"})
    void retainsRequestedResultRoleAndExplicitAbstention(Role role) {
        OpenAiClient client = mock(OpenAiClient.class);
        when(client.generate(anyString(), any(), eq(StructuredInteractionAnalyzer.ProviderOutput.class)))
            .thenReturn(new StructuredInteractionAnalyzer.ProviderOutput(2,
                List.of(new StructuredInteractionAnalyzer.Selection("shape", role, "candidate")),
                List.of(new StructuredInteractionAnalyzer.Abstention("unknown-shape", role))));
        InteractionAnalyzer.Resolution result = new StructuredInteractionAnalyzer(client).decide(new InteractionAnalyzer.Batch(2,
            List.of(new InteractionAnalyzer.Decision("shape", role, "education.university.schoolName", List.of()),
                new InteractionAnalyzer.Decision("unknown-shape", role, "education.university.schoolName", List.of()))));
        assertThat(result.results()).containsExactly(
            new InteractionAnalyzer.Selected("shape", role, "candidate"),
            new InteractionAnalyzer.Abstained("unknown-shape", role));
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"REPEAT_ADD", "SECTION_REVEAL", "ROW_KIND_OPTION"})
    void rejectsStructureRolesAsUnsupportedWithoutCallingOpenAi(Role role) {
        OpenAiClient client = mock(OpenAiClient.class);
        InteractionAnalyzer.Batch batch = new InteractionAnalyzer.Batch(2, List.of(
            new InteractionAnalyzer.Decision("search", Role.SEARCH_POPUP_OPENER,
                "education.university.schoolName", List.of()),
            new InteractionAnalyzer.Decision("structure", role, "education.university.schoolName", List.of())));

        assertThatThrownBy(() -> new StructuredInteractionAnalyzer(client).decide(batch))
            .isInstanceOf(AnalysisFailedException.class)
            .hasMessageContaining("UNSUPPORTED");
        verifyNoInteractions(client);
    }

    @Test
    void asksAnyModelThatSpeaksTheStructuredOutputFormat() {
        List<String> prompts = new ArrayList<>();
        StructuredOutputModel otherProvider = new StructuredOutputModel() {
            @Override
            public <O> O generate(String systemPrompt, Object input, Class<O> outputType) {
                prompts.add(systemPrompt);
                return outputType.cast(new StructuredInteractionAnalyzer.ProviderOutput(2, List.of(),
                    List.of(new StructuredInteractionAnalyzer.Abstention("search", Role.SEARCH_SUBMIT))));
            }
        };

        InteractionAnalyzer.Resolution result = new StructuredInteractionAnalyzer(otherProvider).decide(
            new InteractionAnalyzer.Batch(2, List.of(new InteractionAnalyzer.Decision("search", Role.SEARCH_SUBMIT,
                "education.university.schoolName", List.of()))));

        assertThat(result.results()).containsExactly(new InteractionAnalyzer.Abstained("search", Role.SEARCH_SUBMIT));
        assertThat(prompts).containsExactly(StructuredInteractionAnalyzer.SYSTEM_PROMPT);
    }
}
