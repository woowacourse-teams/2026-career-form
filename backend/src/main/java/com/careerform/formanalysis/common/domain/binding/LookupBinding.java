package com.careerform.formanalysis.common.domain.binding;

import java.util.Map;

public record LookupBinding(
    String profileFieldKey,
    Map<String, String> optionMap
) implements ValueBinding {

    private static final String INVALID = "option lookup 계약이 올바르지 않습니다";

    public LookupBinding {
        require(hasText(profileFieldKey), INVALID);
        require(optionMap != null && !optionMap.isEmpty(), INVALID);
        require(allEntriesHaveText(optionMap), INVALID);
        optionMap = Map.copyOf(optionMap);
    }
    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalArgumentException(message);
        }
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static boolean allEntriesHaveText(Map<String, String> map) {
        return map.entrySet().stream().allMatch(entry -> hasText(entry.getKey()) && hasText(entry.getValue()));
    }
}
