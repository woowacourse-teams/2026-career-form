package com.careerform.formanalysis.ai.provider.jev;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;

import com.careerform.formanalysis.ai.analyzer.choice.TimeBudget;
import com.careerform.ai.model.ChoiceModel;
import com.careerform.formanalysis.generic.interaction.application.port.InteractionAnalyzer;
import com.careerform.formanalysis.ai.analyzer.choice.ChoiceInteractionAnalyzer;
import com.careerform.ai.jev.JevChoiceModel;
import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest.Control;
import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest.Element;
import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest.RelationToTarget;
import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest.Role;
import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest.TargetKind;
import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest.Visibility;
import com.careerform.ai.jev.JevClient;

import tools.jackson.databind.json.JsonMapper;

class JevInteractionAnalyzerTest {
    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final String PINNED_ABSTAIN = "Cannot identify one safe, supported, unambiguous role.";
    private static final String PINNED_CANDIDATE =
        "This observed candidate only; do not choose hidden, disabled, readonly, inert or unrelated controls.";

    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"SEARCH_RESULT_CONTAINER", "SEARCH_RESULT_ITEM", "SEARCH_RESULT_ACTION"})
    void retainsRequestedResultRoleAndExplicitAbstention(Role role) {
        JevClient client = mock(JevClient.class);
        when(client.choose(any(), any())).thenReturn(Map.of("shape", "candidate", "unknown-shape", JevClient.ABSTAIN));
        ChoiceInteractionAnalyzer analyzer =
            new ChoiceInteractionAnalyzer(new JevChoiceModel(client), TimeBudget.unlimited());
        var result = analyzer.decide(new InteractionAnalyzer.Batch(2,
            List.of(new InteractionAnalyzer.Decision("shape", role, "education.university.schoolName", List.of()),
                new InteractionAnalyzer.Decision("unknown-shape", role, "education.university.schoolName", List.of()))));
        assertThat(result.results()).containsExactly(
            new InteractionAnalyzer.Selected("shape", role, "candidate"),
            new InteractionAnalyzer.Abstained("unknown-shape", role));
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"SEARCH_.*", "CALENDAR_.*"}, mode = EnumSource.Mode.MATCH_ANY)
    void keepsExistingSearchAndCalendarStateAndCriteria(Role role) {
        var captured = capture(Map.of("d1", JevClient.ABSTAIN), batch(
            new InteractionAnalyzer.Decision("d1", role, "education.university.schoolName", List.of(button("c1_1")))));

        var question = captured.questions().get("d1");
        assertThat(captured.questions()).containsOnlyKeys("d1");
        assertThat(question.criteria()).containsExactlyInAnyOrderEntriesOf(
            Map.of(JevClient.ABSTAIN, PINNED_ABSTAIN, "c1_1", PINNED_CANDIDATE));
        assertThat(MAPPER.writeValueAsString(captured.state())).isEqualTo("{\"d1\":{\"role\":\"" + role.name()
            + "\",\"canonicalFieldKey\":\"education.university.schoolName\",\"candidates\":["
            + MAPPER.writeValueAsString(button("c1_1")) + "]}}");
    }

    @Test
    void asksRepeatAddAndSectionRevealWithStructureCriteria() {
        var captured = capture(Map.of("d1", "c1_2", "d2", JevClient.ABSTAIN), batch(
            new InteractionAnalyzer.Decision("d1", Role.REPEAT_ADD, "education.university.schoolName",
                List.of(button("c1_1"), button("c1_2"))),
            new InteractionAnalyzer.Decision("d2", Role.SECTION_REVEAL, "careers.career.companyName",
                List.of(button("c2_1")))));

        assertThat(captured.questions().get("d1").criteria()).containsExactlyInAnyOrderEntriesOf(Map.of(
            JevClient.ABSTAIN, com.careerform.formanalysis.ai.analyzer.choice.ChoiceInteractionAnalyzer.REPEAT_ADD_ABSTAIN_CRITERION,
            "c1_1", com.careerform.formanalysis.ai.analyzer.choice.ChoiceInteractionAnalyzer.REPEAT_ADD_CRITERION,
            "c1_2", com.careerform.formanalysis.ai.analyzer.choice.ChoiceInteractionAnalyzer.REPEAT_ADD_CRITERION));
        assertThat(captured.questions().get("d2").criteria()).containsExactlyInAnyOrderEntriesOf(Map.of(
            JevClient.ABSTAIN, com.careerform.formanalysis.ai.analyzer.choice.ChoiceInteractionAnalyzer.SECTION_REVEAL_ABSTAIN_CRITERION,
            "c2_1", com.careerform.formanalysis.ai.analyzer.choice.ChoiceInteractionAnalyzer.SECTION_REVEAL_CRITERION));
        assertThat(com.careerform.formanalysis.ai.analyzer.choice.ChoiceInteractionAnalyzer.REPEAT_ADD_CRITERION).startsWith("ADD:");
        assertThat(com.careerform.formanalysis.ai.analyzer.choice.ChoiceInteractionAnalyzer.SECTION_REVEAL_CRITERION).startsWith("REVEAL:");
        assertThat(captured.result().results()).containsExactly(
            new InteractionAnalyzer.Selected("d1", Role.REPEAT_ADD, "c1_2"),
            new InteractionAnalyzer.Abstained("d2", Role.SECTION_REVEAL));
    }

    @Test
    void asksEveryRowKindTargetSeparatelyAndRestoresTheChosenOption() {
        List<InteractionAnalyzer.Decision> decisions = Arrays.stream(TargetKind.values())
            .map(kind -> new InteractionAnalyzer.Decision("d" + (kind.ordinal() + 1), Role.ROW_KIND_OPTION,
                "education.university.schoolName", List.of(option("c" + (kind.ordinal() + 1) + "_1"),
                    option("c" + (kind.ordinal() + 1) + "_2")), kind))
            .toList();
        var captured = capture(Map.of("d1", JevClient.ABSTAIN, "d2", JevClient.ABSTAIN, "d3", JevClient.ABSTAIN,
            "d4", "c4_2", "d5", JevClient.ABSTAIN), new InteractionAnalyzer.Batch(2, decisions));

        for (TargetKind kind : TargetKind.values()) {
            String id = "d" + (kind.ordinal() + 1);
            var question = captured.questions().get(id);
            assertThat(question.criteria()).containsExactlyInAnyOrderEntriesOf(Map.of(
                JevClient.ABSTAIN, com.careerform.formanalysis.ai.analyzer.choice.ChoiceInteractionAnalyzer.rowKindAbstainCriterion(kind),
                "c" + (kind.ordinal() + 1) + "_1", com.careerform.formanalysis.ai.analyzer.choice.ChoiceInteractionAnalyzer.rowKindCriterion(kind),
                "c" + (kind.ordinal() + 1) + "_2", com.careerform.formanalysis.ai.analyzer.choice.ChoiceInteractionAnalyzer.rowKindCriterion(kind)));
        }
        assertThat(captured.result().results()).contains(
            new InteractionAnalyzer.Selected("d4", Role.ROW_KIND_OPTION, "c4_2"),
            new InteractionAnalyzer.Abstained("d1", Role.ROW_KIND_OPTION));
    }

    private static InteractionAnalyzer.Batch batch(InteractionAnalyzer.Decision... decisions) {
        return new InteractionAnalyzer.Batch(2, List.of(decisions));
    }

    private static InteractionAnalyzer.Candidate button(String id) {
        return new InteractionAnalyzer.Candidate(id, Element.BUTTON, Control.BUTTON, Visibility.VISIBLE,
            false, false, false, RelationToTarget.SAME_FIELD_GROUP, List.of(), false);
    }

    private static InteractionAnalyzer.Candidate option(String id) {
        return new InteractionAnalyzer.Candidate(id, Element.SELECT, Control.OPTION, Visibility.VISIBLE,
            false, false, false, RelationToTarget.SAME_REPEAT_ROW, List.of(), false);
    }

    private static Captured capture(Map<String, String> answers, InteractionAnalyzer.Batch batch) {
        JevClient client = mock(JevClient.class);
        ArgumentCaptor<Object> state = ArgumentCaptor.captor();
        ArgumentCaptor<Map<String, ChoiceModel.Question>> questions = ArgumentCaptor.captor();
        when(client.choose(state.capture(), questions.capture())).thenReturn(answers);
        var result = new ChoiceInteractionAnalyzer(new JevChoiceModel(client), TimeBudget.unlimited()).decide(batch);
        return new Captured(state.getValue(), questions.getValue(), result);
    }

    private record Captured(Object state, Map<String, ChoiceModel.Question> questions,
        InteractionAnalyzer.Resolution result) {
    }
}
