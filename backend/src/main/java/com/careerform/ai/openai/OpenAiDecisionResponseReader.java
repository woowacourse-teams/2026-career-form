package com.careerform.ai.openai;

import java.util.LinkedHashMap;
import java.util.Map;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import com.careerform.ai.model.ChoiceModel.Judgement;
import com.careerform.ai.model.ChoiceModel.Question;

/** 200 응답 본문을 질문별 판단으로 읽는다. 거절했거나 질문, 선택지와 맞지 않으면 {@link IllegalArgumentException}으로 거부한다. */
final class OpenAiDecisionResponseReader {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    /** JEV answer와 같은 허용 오차를 쓴다. 공식 문서에는 확률 합의 정밀도가 없다. */
    private static final double PROBABILITY_SUM_TOLERANCE = 0.05;

    private OpenAiDecisionResponseReader() {
    }

    /** 읽은 답과 공급자가 알려 준 사용량, 모델 이름. 알려 주지 않은 값은 null이다. */
    record Read(Map<String, Judgement> judgements, Long inputTokens, Long outputTokens, String observedModel) {
    }

    static Read read(String body, Map<String, Question> questions) {
        JsonNode root = JSON.readTree(body);
        JsonNode answers = root.path("answers");
        require(answers.isArray() && answers.size() == questions.size(), "ANSWER_COUNT");
        Map<String, Judgement> judgements = new LinkedHashMap<>();
        for (JsonNode answer : answers) {
            String id = answer.path("name").asString("");
            require(questions.containsKey(id), "NAME");
            require(judgements.put(id, judgement(answer, questions.get(id))) == null, "DUPLICATE");
        }
        JsonNode usage = root.path("usage");
        return new Read(Map.copyOf(judgements), tokens(usage.path("input_tokens")), tokens(usage.path("output_tokens")),
            root.path("model").isString() ? root.path("model").asString() : null);
    }

    private static Judgement judgement(JsonNode answer, Question question) {
        require("choice".equals(answer.path("type").asString("")), "TYPE");
        String choice = answer.path("choice").asString("");
        require(question.criteria().containsKey(choice), "CHOICE");
        return Judgement.of(choice, probability(answer.path("confidence")),
            probabilities(answer.path("probabilities"), question));
    }

    private static Map<String, Double> probabilities(JsonNode node, Question question) {
        Map<String, Double> probabilities = new LinkedHashMap<>();
        for (JsonNode option : node) {
            probabilities.put(option.path("value").asString(""), probability(option.path("probability")));
        }
        require(probabilities.keySet().equals(question.criteria().keySet()), "OPTIONS");
        double sum = probabilities.values().stream().mapToDouble(Double::doubleValue).sum();
        require(Math.abs(sum - 1) <= PROBABILITY_SUM_TOLERANCE, "PROBABILITY_SUM");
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
