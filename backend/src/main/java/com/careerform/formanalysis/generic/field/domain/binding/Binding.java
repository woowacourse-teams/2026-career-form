package com.careerform.formanalysis.generic.field.domain.binding;

import java.util.Optional;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

import com.careerform.formanalysis.common.domain.binding.DerivedRecipe;

@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.PROPERTY, property = "type")
@JsonSubTypes({
    @JsonSubTypes.Type(value = NameBinding.class, name = "DERIVED"),
    @JsonSubTypes.Type(value = DatePartBinding.class, name = "DATE_PART")
})
public sealed interface Binding permits NameBinding, DatePartBinding {

    /** 이름 칸 조합 방식. 이름 조합 바인딩이 아니면 빈 값이다. */
    default Optional<DerivedRecipe> nameRecipe() {
        return Optional.empty();
    }

    /** 날짜를 연·월·일로 나눠 넣을 때 맡은 부분. */
    default Optional<DatePart> datePart() {
        return Optional.empty();
    }
}
