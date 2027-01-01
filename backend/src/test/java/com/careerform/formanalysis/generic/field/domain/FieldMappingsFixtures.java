package com.careerform.formanalysis.generic.field.domain;

import java.util.Map;
import java.util.Set;

/** 테스트에서 모델의 답을 짧게 만든다. */
public final class FieldMappingsFixtures {

    private FieldMappingsFixtures() {
    }

    /** 완답 여부를 알리지 않는 답. 어느 섹션도 완답으로 보지 않는다. */
    public static FieldMappings answered(Map<String, FieldMapping> mappings, int modelCalls) {
        return new FieldMappings(mappings, modelCalls, Set.of(), false);
    }
}
