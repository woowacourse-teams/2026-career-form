package com.careerform.ai.openai;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Map.Entry;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import com.careerform.ai.model.ChoiceModel.Judgement;
import com.careerform.ai.model.ChoiceModel.Question;

/**
 * 200 응답 본문을 질문별 판단으로 읽는다. 정상 종료가 아니거나, 거절했거나, 질문 수·선택지·확신도가 맞지 않으면 거부한다.
 * 거부해도 공급자가 알려 준 사용량과 모델 이름은 남길 수 있게 함께 돌려준다.
 */
final class OpenAiChoiceResponseReader {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private OpenAiChoiceResponseReader() {
    }

    /** 읽은 결과. {@code rejection}이 null이 아니면 쓸 수 없는 응답이고 그 이유의 닫힌 이름이다. */
    record Read(Map<String, Judgement> judgements, Long inputTokens, Long outputTokens, String observedModel,
        String rejection) {
    }

    /** {@code maxChars}가 null이면 본문 길이를 검사하지 않는다. */
    static Read read(String body, Map<String, Question> questions, Integer maxChars) {
        Long input = null;
        Long output = null;
        String observedModel = null;
        try {
            if (body == null || (maxChars != null && body.length() > maxChars)) {
                throw new IllegalArgumentException("BODY");
            }
            JsonNode root = JSON.readTree(body);
            JsonNode usage = root.path("usage");
            input = tokens(usage.path("prompt_tokens"));
            output = tokens(usage.path("completion_tokens"));
            observedModel = root.path("model").isString() ? root.path("model").asString() : null;
            JsonNode choice = root.path("choices").path(0);
            if (!"stop".equals(choice.path("finish_reason").asString(""))) {
                throw new IllegalArgumentException("FINISH_REASON");
            }
            JsonNode message = choice.path("message");
            if (!message.path("refusal").isMissingNode() && !message.path("refusal").isNull()) {
                throw new IllegalArgumentException("REFUSAL");
            }
            JsonNode answers = JSON.readTree(message.path("content").asString(""));
            if (!answers.isObject() || answers.size() != questions.size()) {
                throw new IllegalArgumentException("ANSWER_KEYS");
            }
            Map<String, Judgement> judgements = new LinkedHashMap<>();
            for (Entry<String, Question> entry : questions.entrySet()) {
                JsonNode answer = answers.path(entry.getKey());
                String key = answer.path("choice").isString() ? answer.path("choice").asString() : null;
                JsonNode confidence = answer.path("confidence");
                if (key == null || !entry.getValue().criteria().containsKey(key) || !confidence.isNumber()
                    || !Double.isFinite(confidence.asDouble()) || confidence.asDouble() < 0
                    || confidence.asDouble() > 1) {
                    throw new IllegalArgumentException("ANSWER");
                }
                judgements.put(entry.getKey(), new Judgement(key, confidence.asDouble(), Map.of()));
            }
            return new Read(Map.copyOf(judgements), input, output, observedModel, null);
        }
        catch (RuntimeException exception) {
            String reason = exception instanceof IllegalArgumentException
                ? exception.getMessage() : exception.getClass().getSimpleName();
            return new Read(Map.of(), input, output, observedModel, reason);
        }
    }

    private static Long tokens(JsonNode node) {
        return node.isIntegralNumber() && node.asLong() >= 0 ? node.asLong() : null;
    }
}
