package com.careerform.formanalysis.generic.field.domain.binding;

import java.util.Optional;

public record DatePartBinding(DatePart part) implements Binding {
    @Override
    public Optional<DatePart> datePart() {
        return Optional.of(part);
    }
}
