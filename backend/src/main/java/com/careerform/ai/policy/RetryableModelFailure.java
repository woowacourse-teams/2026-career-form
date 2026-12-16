package com.careerform.ai.policy;

import java.time.Duration;
import java.util.function.Predicate;

import com.careerform.ai.model.FailureKind;
import com.careerform.ai.model.ModelCallFailedException;

/**
 * 다시 보낼 만한 모델 호출 실패를 고른다. 공급자가 바로 거절한 응답(한도 초과, 과부하, 서버 오류)만 다시 보내고,
 * 시간 초과와 요청 오류는 다시 보내지 않는다({@link FailureKind#retryable()}). 공급자가 알려 준 대기 시간이
 * {@link #LONGEST_WAIT}보다 길면 그만큼 기다리느니 실패로 올려 다른 길을 찾게 한다.
 * resilience4j가 설정의 클래스 이름으로 만들어 부르므로 public 기본 생성자가 있어야 한다.
 */
public final class RetryableModelFailure implements Predicate<Throwable> {

    /** 공급자가 알려 준 대기 시간을 따르는 상한. 요청 전체 시한 안에 재시도와 폴백이 들어가게 하는 값이다. */
    static final Duration LONGEST_WAIT = Duration.ofSeconds(1);

    @Override
    public boolean test(Throwable failure) {
        return ModelCallFailedException.from(failure)
            .filter(call -> call.kind().retryable())
            .filter(call -> call.retryAfter().map(wait -> wait.compareTo(LONGEST_WAIT) <= 0).orElse(true))
            .isPresent();
    }
}
