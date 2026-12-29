package com.careerform.formanalysis.generic.field.domain;

import java.util.Map;

public record FieldMappings(Map<String, FieldMapping> mappings, int modelCalls) {

    public FieldMappings {
        mappings = Map.copyOf(mappings);
    }

    /** 모델에 묻지 않았다. 답이 없고 호출은 0회다. */
    public static FieldMappings empty() {
        return new FieldMappings(Map.of(), 0);
    }
}
