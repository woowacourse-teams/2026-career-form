package com.careerform.formanalysis.ai.provider;

import java.util.function.Predicate;

import com.careerform.ai.model.ModelCallFailedException;

/**
 * 서킷이 세지 않을 모델 호출 실패를 고른다. 한도 초과와 요청 오류는 공급자 장애가 아니다.
 * resilience4j가 설정의 클래스 이름으로 만들어 부르므로 public 기본 생성자가 있어야 한다.
 */
public final class UncountedModelFailure implements Predicate<Throwable> {

    @Override
    public boolean test(Throwable failure) {
        return ModelCallFailedException.from(failure).filter(call -> !call.kind().countsForCircuit()).isPresent();
    }
}
