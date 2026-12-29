package com.careerform.formanalysis.common.domain.match;

import java.util.Optional;

import com.careerform.formanalysis.common.domain.binding.ValueBinding;

/** 칸에 연결할 프로필 항목이 없다. */
public record NoMatch(String candidateId) implements Result {

    @Override
    public boolean matched() {
        return false;
    }

    @Override
    public Optional<ValueBinding> matchedBinding() {
        return Optional.empty();
    }

    @Override
    public boolean allowsReadonlyWrite() {
        return false;
    }
}
