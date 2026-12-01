package com.careerform.formanalysis.infrastructure.ai.openai.resolver;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.careerform.formanalysis.application.port.InteractionDecisionProvider;
import com.careerform.formanalysis.api.dto.request.InteractionDecisionRequest.Role;
import com.careerform.formanalysis.exception.ResolverException;
import com.careerform.formanalysis.infrastructure.ai.openai.client.OpenAiClient;

class OpenAiInteractionDecisionProviderTest {
    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"SEARCH_RESULT_CONTAINER", "SEARCH_RESULT_ITEM", "SEARCH_RESULT_ACTION"})
    void retainsRequestedResultRoleAndExplicitAbstention(Role role) {
        OpenAiClient client = mock(OpenAiClient.class);
        when(client.generateInteraction(anyString(), any(), eq(OpenAiInteractionDecisionProvider.ProviderOutput.class)))
            .thenReturn(new OpenAiInteractionDecisionProvider.ProviderOutput(2,
                List.of(new OpenAiInteractionDecisionProvider.Selection("shape", role, "candidate")),
                List.of(new OpenAiInteractionDecisionProvider.Abstention("unknown-shape", role))));
        var result = new OpenAiInteractionDecisionProvider(client).decide(new InteractionDecisionProvider.Batch(2,
            List.of(new InteractionDecisionProvider.Decision("shape", role, "education.university.schoolName", List.of()),
                new InteractionDecisionProvider.Decision("unknown-shape", role, "education.university.schoolName", List.of()))));
        assertThat(result.results()).containsExactly(
            new InteractionDecisionProvider.Selected("shape", role, "candidate"),
            new InteractionDecisionProvider.Abstained("unknown-shape", role));
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"REPEAT_ADD", "SECTION_REVEAL", "ROW_KIND_OPTION"})
    void rejectsStructureRolesAsUnsupportedWithoutCallingOpenAi(Role role) {
        OpenAiClient client = mock(OpenAiClient.class);
        var batch = new InteractionDecisionProvider.Batch(2, List.of(
            new InteractionDecisionProvider.Decision("search", Role.SEARCH_POPUP_OPENER,
                "education.university.schoolName", List.of()),
            new InteractionDecisionProvider.Decision("structure", role, "education.university.schoolName", List.of())));

        assertThatThrownBy(() -> new OpenAiInteractionDecisionProvider(client).decide(batch))
            .isInstanceOf(ResolverException.class)
            .hasMessageContaining("UNSUPPORTED");
        verifyNoInteractions(client);
    }
}
