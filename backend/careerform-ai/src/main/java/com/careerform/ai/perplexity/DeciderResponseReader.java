package com.careerform.ai.perplexity;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import com.careerform.ai.model.ChoiceModel.Judgement;
import com.careerform.ai.model.ChoiceModel.Question;

/** 200 응답 본문을 질문별 판단으로 읽는다. 질문이나 선택지와 맞지 않는 응답은 {@link IllegalArgumentException}으로 거부한다. */
final class DeciderResponseReader {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    /** 공식 문서는 확률 합이 대략 1이라고만 한다. JEV answer와 같은 허용 오차를 쓴다. */
    private static final double PROBABILITY_SUM_TOLERANCE = 0.05;
    /** 허용 경계가 이진 부동소수점 오차로 거부되지 않게 하는 여유다. */
    private static final double EPSILON = 1e-9;

    private DeciderResponseReader() {
    }

    /** 읽은 답과 공급자가 알려 준 사용량, 모델 이름. 알려 주지 않은 값은 null이다. */
    record Read(Map<String, Judgement> judgements, Long inputTokens, Long outputTokens, String observedModel) {
    }

    static Read read(String body, Map<String, Question> questions) {
        JsonNode root = JSON.readTree(body);
        JsonNode answers = root.path("answers");
        require(answers.isObject() && new HashSet<>(answers.propertyNames()).equals(questions.keySet()), "ANSWER_KEYS");
        Map<String, Judgement> judgements = new LinkedHashMap<>();
        questions.forEach((id, question) -> judgements.put(id, judgement(answers.path(id), question)));
        JsonNode usage = root.path("usage");
        return new Read(Map.copyOf(judgements), tokens(usage.path("input_tokens")), tokens(usage.path("output_tokens")),
            root.path("model").isString() ? root.path("model").asString() : null);
    }

    private static Judgement judgement(JsonNode answer, Question question) {
        require("choice".equals(answer.path("type").asString("")), "TYPE");
        String choice = answer.path("choice").asString("");
        require(question.criteria().containsKey(choice), "CHOICE");
        double confidence = probability(answer.path("confidence"));
        Map<String, Double> probabilities = probabilities(answer.path("probabilities"), question);
        double highest = probabilities.values().stream().mapToDouble(Double::doubleValue).max().orElse(0);
        require(probabilities.get(choice) >= highest, "NOT_HIGHEST");
        return Judgement.of(choice, confidence, probabilities);
    }

    private static Map<String, Double> probabilities(JsonNode node, Question question) {
        require(node.isObject() && new HashSet<>(node.propertyNames()).equals(question.criteria().keySet()), "OPTIONS");
        Map<String, Double> probabilities = new LinkedHashMap<>();
        node.propertyNames().forEach(option -> probabilities.put(option, probability(node.path(option))));
        double sum = probabilities.values().stream().mapToDouble(Double::doubleValue).sum();
        require(Math.abs(sum - 1) <= PROBABILITY_SUM_TOLERANCE + EPSILON, "PROBABILITY_SUM");
        return probabilities;
    }

    private static double probability(JsonNode node) {
        require(node.isNumber(), "NUMBER");
        double value = node.asDouble();
        require(value >= 0 && value <= 1, "RANGE");
        return value;
    }

    private static Long tokens(JsonNode node) {
        return node.isIntegralNumber() && node.asLong() >= 0 ? node.asLong() : null;
    }

    private static void require(boolean condition, String reason) {
        if (!condition) {
            throw new IllegalArgumentException(reason);
        }
    }
}
