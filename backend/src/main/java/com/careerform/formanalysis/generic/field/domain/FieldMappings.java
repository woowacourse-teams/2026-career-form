package com.careerform.formanalysis.generic.field.domain;

import java.util.Map;
import java.util.Set;

/**
 * 모델이 칸마다 낸 답.
 *
 * @param modelCalls 공급자에 보낸 호출 수. 실패한 호출도 센다
 * @param completeSections 주 공급자가 물은 질문에 모두 답한 섹션의 식별자. 공급자가 실패한 섹션, 답이 빠진 섹션,
 *     대체 모델이 답한 섹션, 묻지 않은 섹션은 없다
 * @param callFailed 공급자 호출이 하나라도 실패했거나 대체 모델이 답했거나 시한 안에 끝나지 못했는지
 */
public record FieldMappings(
    Map<String, FieldMapping> mappings,
    int modelCalls,
    Set<String> completeSections,
    boolean callFailed
) {

    public FieldMappings {
        mappings = Map.copyOf(mappings);
        completeSections = Set.copyOf(completeSections);
    }

    /** 완답 여부를 알리지 않는 답. 어느 섹션도 완답으로 보지 않는다. */
    public static FieldMappings of(Map<String, FieldMapping> mappings, int modelCalls) {
        return new FieldMappings(mappings, modelCalls, Set.of(), false);
    }

    /** 모델에 묻지 않았다. 답이 없고 호출은 0회다. */
    public static FieldMappings empty() {
        return new FieldMappings(Map.of(), 0, Set.of(), false);
    }
}
