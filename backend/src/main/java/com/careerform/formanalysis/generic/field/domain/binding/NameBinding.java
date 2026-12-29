package com.careerform.formanalysis.generic.field.domain.binding;

import java.util.Optional;

import com.careerform.formanalysis.common.domain.binding.DerivedRecipe;

public record NameBinding(DerivedRecipe recipe) implements Binding {
    @Override
    public Optional<DerivedRecipe> nameRecipe() {
        return Optional.of(recipe);
    }
}
