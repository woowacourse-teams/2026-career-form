package com.careerform.formanalysis.common.domain.binding;

import java.util.Map;

/** A labelled custom-menu option whose submitted code is verified by the site policy. */
public record ButtonOptionBinding(
    String profileFieldKey,
    Map<String, String> optionMap,
    Map<String, String> optionCodeMap
) implements ValueBinding {

    private static final String INVALID = "button option 계약이 올바르지 않습니다";

    public ButtonOptionBinding {
        require(hasText(profileFieldKey), INVALID);
        require(optionMap != null && !optionMap.isEmpty(), INVALID);
        require(optionCodeMap != null && !optionCodeMap.isEmpty(), INVALID);
        Map<String, String> mappings = Map.copyOf(optionMap);
        Map<String, String> codes = Map.copyOf(optionCodeMap);
        require(allEntriesHaveText(mappings), INVALID);
        require(codes.keySet().containsAll(mappings.values()), INVALID);
        require(allEntriesHaveText(codes), INVALID);
        optionMap = mappings;
        optionCodeMap = codes;
    }

    @Override
    public boolean selectsButtonOption() {
        return true;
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
