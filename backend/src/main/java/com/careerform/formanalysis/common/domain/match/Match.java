package com.careerform.formanalysis.common.domain.match;

import java.util.Optional;

import com.careerform.formanalysis.common.domain.binding.DirectBinding;
import com.careerform.formanalysis.common.domain.binding.ValueBinding;

/** 칸 하나가 프로필 항목과 연결됐다. 값은 바인딩이 정한 방식으로 가져온다. */
public record Match(
    String candidateId,
    ValueBinding valueBinding,
    boolean allowsReadonlyWrite
) implements Result {

    public static Match of(String candidateId, String profileFieldKey) {
        return of(candidateId, profileFieldKey, false);
    }

    public static Match of(String candidateId, String profileFieldKey, boolean allowsReadonlyWrite) {
        return new Match(candidateId, new DirectBinding(profileFieldKey), allowsReadonlyWrite);
    }

    public static Match of(String candidateId, ValueBinding valueBinding) {
        return new Match(candidateId, valueBinding, false);
    }

    public static Match of(String candidateId, ValueBinding valueBinding, boolean allowsReadonlyWrite) {
        return new Match(candidateId, valueBinding, allowsReadonlyWrite);
    }

    @Override
    public boolean matched() {
        return true;
    }

    @Override
    public Optional<ValueBinding> matchedBinding() {
        return Optional.ofNullable(valueBinding);
    }
}
