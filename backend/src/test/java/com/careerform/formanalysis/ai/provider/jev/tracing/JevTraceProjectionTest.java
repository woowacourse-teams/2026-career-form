package com.careerform.formanalysis.ai.provider.jev.tracing;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import com.careerform.ai.model.ChoiceModel;
import com.careerform.formanalysis.ai.analyzer.choice.ChoiceInteractionAnalyzer;

class JevTraceProjectionTest {
    private static final String SECRET = "SYNTHETIC_PRIVATE_8421";

    @Test
    void arbitraryInstructionsAndCriteriaAreNotCopied() {
        Map<String, Object> state = Map.of("decision_0", Map.of("role", "SEARCH_SUBMIT", "candidates", List.of()));
        JevTraceProjection projection = JevTraceProjection.create(state, Map.of("decision_0", new ChoiceModel.Question(SECRET,
            Map.of("ABSTAIN", SECRET, SECRET, SECRET))));
        assertThat(projection.inputs().toString()).doesNotContain(SECRET).contains("UNRECOGNIZED_INSTRUCTION");
    }

    @Test
    void oversizedInputsProduceBoundedMetadataOnlyProjection() {
        Map<String, Object> state = Map.of("decision_0", Map.of("label", SECRET.repeat(10000)));
        JevTraceProjection projection = JevTraceProjection.create(state,
            Map.of("decision_0", new ChoiceModel.Question(SECRET, Map.of("ABSTAIN", SECRET))));
        assertThat(projection.inputs()).containsEntry("projection", "INPUT_LIMIT");
        assertThat(projection.inputs().toString().length()).isLessThan(100);
    }

    @Test
    void projectsInteractionReferencesAndFiniteStructuralEvidence() {
        String id = SECRET + "_decision";
        String candidate = SECRET + "_candidate";
        String role = "SEARCH_RESULT_ACTION";
        Map<String, Object> state = Map.of(id, Map.of("role", role, "canonicalFieldKey", "education.university.schoolName",
            "candidates", List.of(Map.of("candidateId", candidate, "label", SECRET,
                "visibility", "visible", "relationToTarget", "DIALOG_CONTROL",
                "structure", Map.of("tag", "button", "activation", "native", "depth", 2)))));
        Map<String, ChoiceModel.Question> questions = Map.of(id, new ChoiceModel.Question(ChoiceInteractionAnalyzer.instructions(role, id),
            Map.of("ABSTAIN", ChoiceInteractionAnalyzer.ABSTAIN_CRITERION,
                candidate, ChoiceInteractionAnalyzer.CANDIDATE_CRITERION)));
        JevTraceProjection projection = JevTraceProjection.create(state, questions);
        Map<String, Object> output = projection.answer(id, candidate, 0.9, Map.of(candidate, 0.9, "ABSTAIN", 0.1), candidate, 0.8);
        assertThat(output).containsEntry("questionId", "decision_0").containsEntry("providerChoice", "candidate_0")
            .containsEntry("clientSelection", "candidate_0").containsEntry("resolverOutcome", "SELECTED")
            .containsEntry("probabilities", Map.of("candidate_0", 0.9, "ABSTAIN", 0.1));
        JsonMapper mapper = JsonMapper.builder().build();
        JsonNode wire = mapper.readTree(mapper.writeValueAsString(projection.inputs()));
        JsonNode evidence = wire.get("state").get("decision_0").get("candidates").get(0);
        assertThat(evidence.get("candidateId").asString()).isEqualTo("candidate_0");
        assertThat(evidence.get("structure").get("activation").asString()).isEqualTo("native");
        assertThat(evidence.get("structure").get("depth").asInt()).isEqualTo(2);
        assertThat(projection.inputs().toString()).doesNotContain(SECRET);
    }

    @Test
    void abstentionIsRecordedAsAbstainedNotSelected() {
        String id = "decision_secret";
        String candidate = "candidate_secret";
        String role = "SEARCH_SUBMIT";
        Map<String, Object> state = Map.of(id, Map.of("role", role, "candidates", List.of(Map.of("candidateId", candidate))));
        Map<String, ChoiceModel.Question> questions = Map.of(id, new ChoiceModel.Question(ChoiceInteractionAnalyzer.instructions(role, id),
            Map.of("ABSTAIN", ChoiceInteractionAnalyzer.ABSTAIN_CRITERION,
                candidate, ChoiceInteractionAnalyzer.CANDIDATE_CRITERION)));
        JevTraceProjection projection = JevTraceProjection.create(state, questions);
        Map<String, Object> abstained = projection.answer(id, candidate, 0.7,
            Map.of(candidate, 0.7, "ABSTAIN", 0.3), "ABSTAIN", 0.8);
        assertThat(abstained).containsEntry("clientSelection", "ABSTAIN").containsEntry("resolverOutcome", "ABSTAINED");
    }
}
