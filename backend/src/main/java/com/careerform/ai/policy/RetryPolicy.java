package com.careerform.ai.policy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 공급자가 잠시 거절했을 때(예: 429) 몇 번 더, 얼마나 기다렸다가 보낼지. 라이브러리는 방식을 정하지 않고 쓰는 쪽이 넘긴다.
 * 자주 쓰는 방식은 {@link #none()}, {@link #fixed}, {@link #linear}, {@link #exponential}, {@link #exponentialJitter}로
 * 만들고, 서버가 알려 준 대기 시간을 따르려면 {@link #honorRetryAfter}로 감싼다.
 */
@FunctionalInterface
public interface RetryPolicy {

    /** {@code retry}번째(0부터) 재시도 전에 기다릴 시간. 더 재시도하지 않으면 빈 값이다. */
    Optional<Duration> delayBefore(int retry);

    /**
     * 서버가 {@code Retry-After}로 알려 준 대기 시간을 함께 받는다. 기본은 헤더를 무시한다.
     * 헤더를 따르려면 {@link #honorRetryAfter}를 쓴다.
     */
    default Optional<Duration> delayBefore(int retry, Optional<Duration> retryAfter) {
        return delayBefore(retry);
    }

    static RetryPolicy none() {
        return retry -> Optional.empty();
    }

    /** 최대 {@code maxRetries}번, 매번 같은 시간을 기다린다. 예: 500ms, 500ms, 500ms */
    static RetryPolicy fixed(int maxRetries, Duration delay) {
        validate(maxRetries, delay);
        return retry -> retry < maxRetries ? Optional.of(delay) : Optional.empty();
    }

    /** 최대 {@code maxRetries}번, 재시도마다 {@code step}만큼 늘려 기다린다. 예: 500ms, 1s, 1.5s */
    static RetryPolicy linear(int maxRetries, Duration step) {
        validate(maxRetries, step);
        return retry -> retry < maxRetries ? Optional.of(step.multipliedBy(retry + 1L)) : Optional.empty();
    }

    /** 최대 {@code maxRetries}번, {@code initialDelay}에서 시작해 재시도마다 두 배로 기다린다. 예: 500ms, 1s, 2s */
    static RetryPolicy exponential(int maxRetries, Duration initialDelay) {
        validate(maxRetries, initialDelay);
        return retry -> retry < maxRetries ? Optional.of(initialDelay.multipliedBy(1L << retry)) : Optional.empty();
    }

    /**
     * 지수 백오프 값(상한이 있으면 상한까지)과 0 사이에서 무작위로 기다린다(full jitter).
     * 여러 클라이언트가 같은 순간에 다시 몰리는 것을 막는다. {@code maxDelay}가 null이면 상한을 두지 않는다.
     */
    static RetryPolicy exponentialJitter(int maxRetries, Duration initialDelay, Duration maxDelay) {
        validate(maxRetries, initialDelay);
        if (maxDelay != null && maxDelay.isNegative()) {
            throw new IllegalStateException("Invalid retry policy");
        }
        RetryPolicy exponential = exponential(maxRetries, initialDelay);
        return retry -> exponential.delayBefore(retry).map(delay -> {
            Duration bound = maxDelay != null && delay.compareTo(maxDelay) > 0 ? maxDelay : delay;
            return Duration.ofNanos(ThreadLocalRandom.current().nextLong(bound.toNanos() + 1));
        });
    }

    /**
     * 서버가 {@code Retry-After}를 보냈으면 그 시간을 기다리고, 없으면 {@code fallback}대로 기다린다.
     * 재시도 횟수는 {@code fallback}을 따른다. 헤더 값에 상한은 두지 않는다.
     */
    static RetryPolicy honorRetryAfter(RetryPolicy fallback) {
        if (fallback == null) {
            throw new IllegalStateException("Invalid retry policy");
        }
        return new RetryPolicy() {
            @Override
            public Optional<Duration> delayBefore(int retry) {
                return fallback.delayBefore(retry);
            }

            @Override
            public Optional<Duration> delayBefore(int retry, Optional<Duration> retryAfter) {
                Optional<Duration> planned = fallback.delayBefore(retry);
                return planned.isEmpty() ? planned : Optional.of(retryAfter.orElse(planned.get()));
            }
        };
    }

    /** {@code Retry-After} 헤더 값(초 또는 HTTP 날짜)을 대기 시간으로 읽는다. 지난 시각은 0, 읽을 수 없으면 빈 값이다. */
    static Optional<Duration> retryAfter(String header, Clock clock) {
        if (header == null || header.isBlank()) {
            return Optional.empty();
        }
        String value = header.trim();
        if (value.chars().allMatch(Character::isDigit)) {
            try {
                return Optional.of(Duration.ofSeconds(Long.parseLong(value)));
            } catch (NumberFormatException exception) {
                return Optional.empty();
            }
        }
        try {
            Instant at = ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant();
            Duration wait = Duration.between(clock.instant(), at);
            return Optional.of(wait.isNegative() ? Duration.ZERO : wait);
        } catch (DateTimeParseException exception) {
            return Optional.empty();
        }
    }

    private static void validate(int maxRetries, Duration delay) {
        if (maxRetries < 0 || delay == null || delay.isNegative()) {
            throw new IllegalStateException("Invalid retry policy");
        }
    }
}
