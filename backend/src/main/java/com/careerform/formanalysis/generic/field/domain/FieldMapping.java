package com.careerform.formanalysis.generic.field.domain;

import java.util.Optional;

import com.careerform.formanalysis.common.domain.binding.DerivedRecipe;
import com.careerform.formanalysis.generic.field.domain.binding.Binding;
import com.careerform.formanalysis.generic.field.domain.decision.Reason;

public record FieldMapping(
    String profileFieldKey,
    double confidence,
    boolean categoryConfirmed,
    Reason reason,
    Binding binding
) {

    public FieldMapping(String profileFieldKey, double confidence, boolean categoryConfirmed, Reason reason) {
        this(profileFieldKey, confidence, categoryConfirmed, reason, null);
    }

    /** 이름 조합 바인딩이면 그 조합 방식. */
    public Optional<DerivedRecipe> nameRecipe() {
        return binding == null ? Optional.empty() : binding.nameRecipe();
    }
}
