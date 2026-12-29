package com.careerform.formanalysis.common.domain.match;

import java.util.Optional;

import com.careerform.formanalysis.common.domain.binding.ValueBinding;

/** 칸 하나의 매칭 결과. 연결됐는지와 연결된 바인딩을 묻는 쪽이 타입을 따지지 않게 한다. */
public sealed interface Result permits Match, NoMatch {

    String candidateId();

    boolean matched();

    /** 연결된 바인딩. 연결되지 않았거나 바인딩이 비어 있으면 빈 값이다. */
    Optional<ValueBinding> matchedBinding();

    /** 읽기 전용 텍스트 칸에도 쓸 수 있는지. 연결되지 않았으면 false다. */
    boolean allowsReadonlyWrite();

    /** 프로필 값을 그대로 넣는 바인딩이면 그 항목 키. */
    default Optional<String> directProfileKey() {
        return matchedBinding().flatMap(ValueBinding::directProfileKey);
    }
}
