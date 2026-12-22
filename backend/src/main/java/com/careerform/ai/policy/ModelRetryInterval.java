package com.careerform.ai.policy;

import java.time.Duration;
import java.util.Optional;

import io.github.resilience4j.core.IntervalBiFunction;
import io.github.resilience4j.core.IntervalFunction;
import io.github.resilience4j.core.functions.Either;

import com.careerform.ai.model.ModelCallFailedException;

/**
 * 다시 보내기 전에 쉴 시간(밀리초). 공급자가 대기 시간을 알려 줬으면 그만큼 쉬고, 없으면 0.5초에서 시작해 두 배씩 늘리며
 * 위아래로 25%까지 흔든다. 같이 거절당한 호출들이 같은 순간에 다시 몰리지 않게 한다.
 * resilience4j가 설정의 클래스 이름으로 만들어 부르므로 public 기본 생성자가 있어야 한다.
 */
public final class ModelRetryInterval implements IntervalBiFunction<Object> {

    private static final IntervalFunction BACKOFF =
        IntervalFunction.ofExponentialRandomBackoff(Duration.ofMillis(500), 2.0, 0.25);

    @Override
    public Long apply(Integer attempt, Either<Throwable, Object> outcome) {
        return outcome.fold(ModelCallFailedException::from, answer -> Optional.<ModelCallFailedException>empty())
            .flatMap(ModelCallFailedException::retryAfter)
            .map(Duration::toMillis)
            .orElseGet(() -> BACKOFF.apply(attempt));
    }
}
