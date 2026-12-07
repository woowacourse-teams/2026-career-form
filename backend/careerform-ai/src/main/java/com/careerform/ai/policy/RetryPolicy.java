package com.careerform.ai.policy;

import java.time.Duration;
import java.util.Optional;

/**
 * 공급자가 잠시 거절했을 때(예: 429) 몇 번 더, 얼마나 기다렸다가 보낼지. 라이브러리는 방식을 정하지 않고 쓰는 쪽이 넘긴다.
 * 자주 쓰는 방식은 {@link #none()}, {@link #fixed}, {@link #exponential}로 만들 수 있다.
 */
@FunctionalInterface
public interface RetryPolicy {

    /** {@code retry}번째(0부터) 재시도 전에 기다릴 시간. 더 재시도하지 않으면 빈 값이다. */
    Optional<Duration> delayBefore(int retry);

    static RetryPolicy none() {
        return retry -> Optional.empty();
    }

    /** 최대 {@code maxRetries}번, 매번 같은 시간을 기다린다. */
    static RetryPolicy fixed(int maxRetries, Duration delay) {
        validate(maxRetries, delay);
        return retry -> retry < maxRetries ? Optional.of(delay) : Optional.empty();
    }

    /** 최대 {@code maxRetries}번, {@code initialDelay}에서 시작해 재시도마다 두 배로 기다린다. */
    static RetryPolicy exponential(int maxRetries, Duration initialDelay) {
        validate(maxRetries, initialDelay);
        return retry -> retry < maxRetries ? Optional.of(initialDelay.multipliedBy(1L << retry)) : Optional.empty();
    }

    private static void validate(int maxRetries, Duration delay) {
        if (maxRetries < 0 || delay == null || delay.isNegative()) {
            throw new IllegalStateException("Invalid retry policy");
        }
    }
}
