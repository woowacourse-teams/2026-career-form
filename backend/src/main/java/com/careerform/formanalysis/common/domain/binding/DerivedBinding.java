package com.careerform.formanalysis.common.domain.binding;

import java.util.Optional;
import java.util.function.Predicate;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record DerivedBinding(
    DerivedRecipe recipe,
    @JsonSetter(nulls = Nulls.SET) String profileFieldKey,
    @JsonSetter(nulls = Nulls.SET) String trueLabel,
    @JsonSetter(nulls = Nulls.SET) String falseLabel
) implements ValueBinding {

    private static final String INVALID_LABELS = "boolean 변환 라벨이 올바르지 않습니다";

    public DerivedBinding(DerivedRecipe recipe) {
        this(recipe, null, null, null);
    }

    public DerivedBinding(DerivedRecipe recipe, String profileFieldKey) {
        this(recipe, profileFieldKey, null, null);
    }

    public DerivedBinding {
        require(recipe != null, "조합 recipe가 없습니다");
        require(profileFieldKey == null || !profileFieldKey.isBlank(), "프로필 필드 키가 비어 있습니다");
        require((trueLabel == null) == (falseLabel == null), INVALID_LABELS);
        require(trueLabel == null || (hasText(trueLabel) && hasText(falseLabel)), INVALID_LABELS);
    }

    @Override
    public Optional<DerivedRecipe> derivedRecipe() {
        return Optional.of(recipe);
    }

    /** 조합 recipe만 있는 바인딩은 항목 키가 없어도 다룰 수 있다. */
    @Override
    public boolean usesSupportedKey(Predicate<String> isSupportedProfileKey) {
        return profileFieldKey == null || isSupportedProfileKey.test(profileFieldKey);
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
