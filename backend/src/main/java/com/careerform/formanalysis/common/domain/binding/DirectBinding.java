package com.careerform.formanalysis.common.domain.binding;

import java.util.Optional;

public record DirectBinding(String profileFieldKey) implements ValueBinding {
    public DirectBinding {
        require(hasText(profileFieldKey), "프로필 필드 키가 비어 있습니다");
    }

    @Override
    public Optional<String> directProfileKey() {
        return Optional.of(profileFieldKey);
    }
    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalArgumentException(message);
        }
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
