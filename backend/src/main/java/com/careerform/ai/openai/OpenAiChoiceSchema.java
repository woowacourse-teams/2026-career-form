package com.careerform.ai.openai;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import com.careerform.ai.model.ChoiceModel.Question;

/**
 * 질문마다 선택지 키 하나와 확신도를 받도록 강제하는 엄격 JSON 스키마를 만든다.
 * 엄격 스키마의 enum 값 총수에는 한도(OpenAI 구조화 출력 제한)가 있다. 질문마다 enum을 적으면 질문 수만큼 곱해지므로, 넘으면
 * 같은 선택지를 쓰는 질문끼리 정의 하나를 공유한다. 그래도 넘으면 선택지 키를 enum 없이 문자열로 받고 응답에서 검증한다.
 */
final class OpenAiChoiceSchema {

    /** 공식 한도: 스키마 하나의 모든 enum 속성을 합친 값 수. */
    static final int MAX_ENUM_VALUES = 1000;
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private OpenAiChoiceSchema() {
    }

    static ObjectNode of(Map<String, Question> questions) {
        int enumValues = questions.values().stream().mapToInt(question -> question.criteria().size()).sum();
        boolean inline = enumValues <= MAX_ENUM_VALUES;
        // 한도 안의 요청은 지금까지와 같은 본문을 보내도록, 넘을 때만 공유 정의를 쓴다.
        Map<List<String>, String> shared = new LinkedHashMap<>();
        if (!inline) {
            new TreeMap<>(questions).values().forEach(question -> shared.computeIfAbsent(
                List.copyOf(new TreeMap<>(question.criteria()).keySet()), ignored -> "choices_" + shared.size()));
        }
        boolean referenced = !inline && shared.keySet().stream().mapToInt(List::size).sum() <= MAX_ENUM_VALUES;
        ObjectNode schema = JSON.createObjectNode();
        schema.put("type", "object");
        schema.put("additionalProperties", false);
        ObjectNode properties = schema.putObject("properties");
        ArrayNode required = schema.putArray("required");
        List<String> ids = new ArrayList<>(new TreeMap<>(questions).keySet());
        for (String id : ids) {
            required.add(id);
            ObjectNode answer = properties.putObject(id);
            answer.put("type", "object");
            answer.put("additionalProperties", false);
            ObjectNode fields = answer.putObject("properties");
            ObjectNode choice = fields.putObject("choice");
            List<String> choices = List.copyOf(new TreeMap<>(questions.get(id).criteria()).keySet());
            if (referenced) {
                choice.put("$ref", "#/$defs/" + shared.get(choices));
            }
            else {
                choice.put("type", "string");
                if (inline) {
                    ArrayNode values = choice.putArray("enum");
                    choices.forEach(values::add);
                }
            }
            fields.putObject("confidence").put("type", "number");
            answer.putArray("required").add("choice").add("confidence");
        }
        if (referenced) {
            ObjectNode definitions = schema.putObject("$defs");
            shared.forEach((choices, name) -> {
                ObjectNode definition = definitions.putObject(name);
                definition.put("type", "string");
                ArrayNode values = definition.putArray("enum");
                choices.forEach(values::add);
            });
        }
        return schema;
    }
}
