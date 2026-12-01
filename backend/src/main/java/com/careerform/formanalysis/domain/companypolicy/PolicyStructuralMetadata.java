package com.careerform.formanalysis.domain.companypolicy;

import java.util.Map;
import java.util.Objects;

public final class PolicyStructuralMetadata {

    private PolicyStructuralMetadata() {
    }

    public static boolean matches(
        String structuralName,
        String domId,
        String domName,
        String displayName
    ) {
        return structuralName.equals(domId)
            || structuralName.equals(domName)
            || structuralName.equals(displayName);
    }

    public static <T> T find(
        Map<String, T> values,
        String domId,
        String domName,
        String displayName
    ) {
        String matchedKey = null;
        T matchedValue = null;
        for (String candidateKey : new String[] { domName, domId, displayName }) {
            if (candidateKey == null || !values.containsKey(candidateKey)) {
                continue;
            }
            T candidateValue = values.get(candidateKey);
            if (matchedKey != null && !Objects.equals(matchedValue, candidateValue)) {
                return null;
            }
            matchedKey = candidateKey;
            matchedValue = candidateValue;
        }
        return matchedKey == null ? null : values.get(matchedKey);
    }

    /** 이름 끝의 행 번호나 UUID 접미사를 뗀 구조 이름. */
    public static String baseName(String value) {
        if (value == null) {
            return null;
        }
        int separator = value.lastIndexOf('_');
        if (separator < 0 || separator == value.length() - 1) {
            return value;
        }
        String suffix = value.substring(separator + 1);
        boolean generated = suffix.matches("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
            || suffix.matches("[1-9][0-9]*");
        return generated ? value.substring(0, separator) : value;
    }
}
