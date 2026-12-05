package com.careerform.formanalysis.common.domain.binding;

import java.util.Optional;
import java.util.function.Predicate;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

/** 칸에 넣을 값을 프로필에서 어떻게 가져올지. 회사 정책 규칙에 저장된다. */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY, property = "type")
@JsonSubTypes({
    @JsonSubTypes.Type(value = DirectBinding.class, name = "DIRECT"),
    @JsonSubTypes.Type(value = DerivedBinding.class, name = "DERIVED"),
    @JsonSubTypes.Type(value = LookupBinding.class, name = "LOOKUP"),
    @JsonSubTypes.Type(value = ButtonOptionBinding.class, name = "BUTTON_OPTION")
})
public sealed interface ValueBinding permits DirectBinding, DerivedBinding, LookupBinding, ButtonOptionBinding {
    /** 넣을 프로필 항목. 조합 recipe만 있는 바인딩은 null이다. */
    String profileFieldKey();

    /** 프로필 값을 가공 없이 그대로 넣으면 그 항목 키. */
    default Optional<String> directProfileKey() {
        return Optional.empty();
    }

    /** 조합해서 만드는 값이면 그 조합 방식. */
    default Optional<DerivedRecipe> derivedRecipe() {
        return Optional.empty();
    }

    /** 버튼형 선택지를 눌러서 값을 넣는지. */
    default boolean selectsButtonOption() {
        return false;
    }

    /** 바인딩이 쓰는 프로필 항목을 서버가 다룰 수 있는지. */
    default boolean usesSupportedKey(Predicate<String> isSupportedProfileKey) {
        return isSupportedProfileKey.test(profileFieldKey());
    }
}
