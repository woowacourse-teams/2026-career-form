package com.careerform.formanalysis.ai.analyzer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.careerform.formanalysis.ai.analyzer.choice.TimeBudget;
import com.careerform.formanalysis.ai.provider.AnalysisProviderRegistry;
import com.careerform.formanalysis.ai.analyzer.RoleRoutedInteractionAnalyzer;
import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest.Role;
import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest.TargetKind;
import com.careerform.formanalysis.generic.interaction.application.port.InteractionAnalyzer;
import com.careerform.formanalysis.ai.provider.AnalysisProvider;
import com.careerform.formanalysis.ai.config.AnalysisProviderSelection;
import com.careerform.formanalysis.ai.analyzer.choice.ChoiceInteractionAnalyzer;
import com.careerform.ai.jev.JevChoiceModel;
import com.careerform.ai.jev.JevClient;
import com.careerform.ai.openai.OpenAiClient;
import com.careerform.formanalysis.ai.analyzer.structured.StructuredInteractionAnalyzer;

class RoleRoutedInteractionAnalyzerTest {

    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"REPEAT_ADD", "SECTION_REVEAL", "ROW_KIND_OPTION"})
    void routesStructureRolesWithTheCalendarProvider(Role role) {
        OpenAiClient openai = mock(OpenAiClient.class);
        JevClient jev = mock(JevClient.class);
        when(jev.choose(any(), any())).thenReturn(Map.of("structure", JevClient.ABSTAIN));
        AnalysisProviderRegistry registry = new AnalysisProviderRegistry(List.of(
            provider("openai", new StructuredInteractionAnalyzer(openai)),
            provider("jev", new ChoiceInteractionAnalyzer(new JevChoiceModel(jev), TimeBudget.unlimited()))));
        RoleRoutedInteractionAnalyzer analyzer = new RoleRoutedInteractionAnalyzer(
            new AnalysisProviderSelection(true, "openai", "openai", "jev"), registry);

        InteractionAnalyzer.Resolution resolution = analyzer.decide(new InteractionAnalyzer.Batch(2, List.of(
            new InteractionAnalyzer.Decision("structure", role, "education.university.schoolName", List.of(),
                role == Role.ROW_KIND_OPTION ? TargetKind.BACHELOR : null))));

        assertThat(resolution.results()).containsExactly(new InteractionAnalyzer.Abstained("structure", role));
        verifyNoInteractions(openai);
    }

    @Test
    void routesSearchRolesToAModelAddedOnlyByRegistration() {
        List<Role> asked = new ArrayList<>();
        InteractionAnalyzer added = batch -> {
            batch.decisions().forEach(decision -> asked.add(decision.role()));
            return new InteractionAnalyzer.Resolution(batch.schemaVersion(), batch.decisions().stream()
                .map(decision -> (InteractionAnalyzer.Result) new InteractionAnalyzer.Abstained(
                    decision.decisionId(), decision.role()))
                .toList());
        };
        InteractionAnalyzer calendar = batch -> new InteractionAnalyzer.Resolution(batch.schemaVersion(),
            batch.decisions().stream()
                .map(decision -> (InteractionAnalyzer.Result) new InteractionAnalyzer.Abstained(
                    decision.decisionId(), decision.role()))
                .toList());
        AnalysisProviderRegistry registry = new AnalysisProviderRegistry(List.of(provider("jev", calendar), provider("claude", added)));
        RoleRoutedInteractionAnalyzer analyzer = new RoleRoutedInteractionAnalyzer(
            new AnalysisProviderSelection(true, "jev", "claude", "jev"), registry);

        analyzer.decide(new InteractionAnalyzer.Batch(2, List.of(
            new InteractionAnalyzer.Decision("search", Role.SEARCH_SUBMIT, "education.university.schoolName", List.of()),
            new InteractionAnalyzer.Decision("calendar", Role.CALENDAR_OPENER, "education.university.startDate",
                List.of()))));

        assertThat(asked).containsExactly(Role.SEARCH_SUBMIT);
    }

    private static AnalysisProvider provider(String name, InteractionAnalyzer interaction) {
        return new AnalysisProvider() {
            @Override
            public String provider() {
                return name;
            }

            @Override
            public Optional<InteractionAnalyzer> interaction() {
                return Optional.of(interaction);
            }
        };
    }
}
