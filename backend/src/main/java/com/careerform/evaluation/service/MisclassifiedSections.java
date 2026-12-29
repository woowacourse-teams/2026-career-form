package com.careerform.evaluation.service;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import com.careerform.evaluation.domain.CaseCall;
import com.careerform.evaluation.domain.ObservedItem;

/**
 * 데이터셋의 칸 매핑 요청은 정답 섹션으로 만들어져 있어, 모델이 섹션을 틀려도 칸 매핑에 영향이 없다.
 * 실제 흐름처럼 모델이 분류한 섹션으로 물었을 때의 답을 알려고, 정답과 다르게 분류한 섹션만 모델의 답으로 바꾼 요청을 만든다.
 * 맞게 분류한 섹션은 요청이 같으므로 이미 받은 답을 그대로 쓰면 된다.
 */
final class MisclassifiedSections {

    private static final String ABSTAIN = "ABSTAIN";

    private MisclassifiedSections() {
    }

    /** 다시 물을 호출. 정답은 다시 묻는 칸만 담는다. 모두 맞게 분류했으면 비어 있다. */
    static Optional<CaseCall> fieldsCall(CaseCall fields, Map<String, ObservedItem> classified) {
        Map<String, JsonNode> sections = new LinkedHashMap<>();
        fields.request().path("sections").forEach(section -> sections.put(section.path("sectionId").asString(), section));
        Map<String, String> changed = changedCategories(sections, classified);
        if (changed.isEmpty()) {
            return Optional.empty();
        }
        ObjectNode request = (ObjectNode) fields.request().deepCopy();
        ArrayNode asked = request.putArray("sections");
        Set<String> included = withParents(changed.keySet(), sections);
        Map<String, String> expected = new LinkedHashMap<>();
        sections.forEach((id, section) -> {
            if (!included.contains(id)) {
                return;
            }
            ObjectNode copy = (ObjectNode) section.deepCopy();
            if (changed.containsKey(id)) {
                copy.put("category", changed.get(id));
                collectExpected(section, fields.expected(), expected);
            }
            asked.add(copy);
        });
        return Optional.of(new CaseCall(fields.order(), fields.stage(), fields.kind(), fields.endpoint(),
            fields.requestDigest(), request, expected, fields.estimatedModelCalls()));
    }

    private static Map<String, String> changedCategories(
        Map<String, JsonNode> sections,
        Map<String, ObservedItem> classified
    ) {
        Map<String, String> changed = new HashMap<>();
        sections.forEach((id, section) -> {
            String answer = category(classified.get(id));
            if (!answer.equals(section.path("category").asString(ABSTAIN))) {
                changed.put(id, answer);
            }
        });
        return changed;
    }

    /** 답하지 않았거나 분류에 실패한 섹션은 제품에서 판단 보류로 다룬다. */
    private static String category(ObservedItem item) {
        return item == null || item.value() == null ? ABSTAIN : item.value();
    }

    /** 요청 검증은 상위 섹션이 함께 있어야 통과한다. */
    private static Set<String> withParents(Set<String> ids, Map<String, JsonNode> sections) {
        Set<String> included = new HashSet<>();
        for (String id : ids) {
            String current = id;
            while (current != null && sections.containsKey(current) && included.add(current)) {
                current = sections.get(current).path("parentSectionId").asString(null);
            }
        }
        return included;
    }

    private static void collectExpected(JsonNode section, Map<String, String> truth, Map<String, String> expected) {
        section.findValues("candidateId").stream().map(JsonNode::asString).filter(truth::containsKey)
            .forEach(id -> expected.put(id, truth.get(id)));
    }
}
