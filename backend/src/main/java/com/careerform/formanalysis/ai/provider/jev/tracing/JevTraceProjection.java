package com.careerform.formanalysis.ai.provider.jev.tracing;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Map.Entry;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import com.careerform.formanalysis.ai.analyzer.choice.ChoiceInteractionAnalyzer;
import com.careerform.formanalysis.ai.provider.ProviderTraceProjection;
import com.careerform.ai.jev.JevClient;
import com.careerform.ai.model.ChoiceModel.Question;

/**
 * choose() 호출(버튼·선택지 결정)의 추적 입력과 출력을 닫힌 어휘로 투영한다.
 * Closed vocabulary: arbitrary strings and provider identifiers are never copied.
 */
public final class JevTraceProjection {
    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private final ProviderTraceProjection values = new ProviderTraceProjection();
    private final Map<String, Map<String, String>> choices = new LinkedHashMap<>();
    private final Map<String, Object> inputs;
    private final String stage;

    public static JevTraceProjection create(Object state, Map<String, Question> questions) {
        return new JevTraceProjection(state, questions);
    }

    private JevTraceProjection(Object state, Map<String, Question> questions) {
        String json = MAPPER.writeValueAsString(state);
        if (json.length() > ProviderTraceProjection.MAX_JSON_CHARS || questions.size() > 128 ||
            MAPPER.writeValueAsString(questions).length() > ProviderTraceProjection.MAX_JSON_CHARS) {
            inputs = Map.of("projection", "INPUT_LIMIT");
            stage = "analysis";
            return;
        }
        stage = "interaction";
        JsonNode tree = MAPPER.readTree(json);
        if (!tree.isObject()) {
            inputs = Map.of("projection", "UNSUPPORTED_INPUT");
            return;
        }
        questions.keySet().forEach(id -> values.register("decisionId", id));
        values.collectIdentifiers(tree);
        for (Entry<String, JsonNode> entry : tree.properties()) {
            values.collectIdentifiers(entry.getValue());
        }
        Map<String, Object> safeState = new LinkedHashMap<>();
        for (Entry<String, JsonNode> entry : tree.properties()) {
            safeState.put(values.reference("decisionId", entry.getKey()), values.object(entry.getValue()));
        }
        Map<String, Object> safeQuestions = new LinkedHashMap<>();
        for (Entry<String, Question> entry : questions.entrySet()) {
            String id = entry.getKey();
            String alias = values.reference("decisionId", id);
            Question question = entry.getValue();
            String instruction = "UNRECOGNIZED_INSTRUCTION";
            if (tree.has(id) && tree.get(id).has("role")) {
                String role = ProviderTraceProjection.role(tree.get(id).get("role").asString());
                if (!role.equals("UNRECOGNIZED_ROLE") && ChoiceInteractionAnalyzer.instructions(role, id).equals(question.instructions()))
                    instruction = ChoiceInteractionAnalyzer.instructions(role, alias);
            }
            Map<String, String> aliases = new LinkedHashMap<>();
            Map<String, String> criteria = new LinkedHashMap<>();
            for (Entry<String, String> criterion : question.criteria().entrySet()) {
                String safe = option(criterion.getKey(), criterion.getValue());
                aliases.put(criterion.getKey(), safe);
                criteria.put(safe, criterion(safe, criterion.getValue()));
            }
            choices.put(id, Map.copyOf(aliases));
            safeQuestions.put(alias, Map.of("type", "choice", "instructions", instruction, "criteria", Map.copyOf(criteria)));
        }
        inputs = Map.of("state", Map.copyOf(safeState), "questions", Map.copyOf(safeQuestions));
    }

    private String option(String option, String criterion) {
        if (JevClient.ABSTAIN.equals(option)) return JevClient.ABSTAIN;
        if (criterion.equals(ChoiceInteractionAnalyzer.CANDIDATE_CRITERION))
            return values.reference("candidateId", option);
        return "UNKNOWN_REFERENCE";
    }

    private static String criterion(String option, String raw) {
        if (option.equals("ABSTAIN")) {
            if (raw.equals(ChoiceInteractionAnalyzer.ABSTAIN_CRITERION)) return raw;
        } else if (!option.equals("UNKNOWN_REFERENCE")) {
            if (option.startsWith("candidate_")) return ChoiceInteractionAnalyzer.CANDIDATE_CRITERION;
            return raw;
        }
        return "UNRECOGNIZED_CRITERION";
    }

    public Map<String, Object> inputs() { return inputs; }

    public String stage() { return stage; }

    public Map<String, Object> answer(
        String id,
        String providerChoice,
        double confidence,
        Map<String, Double> probabilities,
        String selection,
        double threshold
    ) {
        if (!choices.containsKey(id)) return Map.of("projection", "UNSUPPORTED_OUTPUT");
        Map<String, String> options = choices.get(id);
        Map<String, Double> safeProbabilities = new LinkedHashMap<>();
        probabilities.forEach((key, value) -> safeProbabilities.put(options.getOrDefault(key, "UNKNOWN_REFERENCE"), value));
        String safeSelection = options.getOrDefault(selection, "UNKNOWN_REFERENCE");
        String outcome = safeSelection.equals("UNKNOWN_REFERENCE") ? "UNKNOWN_OUTCOME"
            : selection.equals(JevClient.ABSTAIN) ? "ABSTAINED" : "SELECTED";
        return Map.of("questionId", values.reference("decisionId", id),
            "providerChoice", options.getOrDefault(providerChoice, "UNKNOWN_REFERENCE"), "confidence", confidence,
            "probabilities", Map.copyOf(safeProbabilities), "clientSelection", safeSelection,
            "minConfidence", threshold, "resolverOutcome", outcome);
    }
}
