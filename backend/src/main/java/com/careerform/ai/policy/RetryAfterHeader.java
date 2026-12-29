package com.careerform.ai.policy;

import java.net.http.HttpHeaders;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Optional;

/** 공급자가 응답 헤더로 알려 준 대기 시간을 읽는다. 밀리초 단위 {@code retry-after-ms}를 {@code Retry-After}보다 먼저 본다. */
public final class RetryAfterHeader {

    private RetryAfterHeader() {
    }

    public static Optional<Duration> read(HttpHeaders headers, Clock clock) {
        return headers.firstValue("retry-after-ms").flatMap(RetryAfterHeader::millis)
            .or(() -> headers.firstValue("Retry-After").flatMap(value -> secondsOrDate(value, clock)));
    }

    /** {@code retry-after-ms} 값(밀리초). 숫자가 아니면 빈 값이다. */
    static Optional<Duration> millis(String header) {
        return digits(header).map(Duration::ofMillis);
    }

    /** {@code Retry-After} 값(초 또는 HTTP 날짜). 지난 시각은 0, 읽을 수 없으면 빈 값이다. */
    static Optional<Duration> secondsOrDate(String header, Clock clock) {
        if (header == null || header.isBlank()) {
            return Optional.empty();
        }
        Optional<Duration> seconds = digits(header).map(Duration::ofSeconds);
        if (seconds.isPresent()) {
            return seconds;
        }
        try {
            Instant at = ZonedDateTime.parse(header.trim(), DateTimeFormatter.RFC_1123_DATE_TIME).toInstant();
            Duration wait = Duration.between(clock.instant(), at);
            return Optional.of(wait.isNegative() ? Duration.ZERO : wait);
        } catch (DateTimeParseException exception) {
            return Optional.empty();
        }
    }

    private static Optional<Long> digits(String header) {
        if (header == null || header.isBlank() || !header.trim().chars().allMatch(Character::isDigit)) {
            return Optional.empty();
        }
        try {
            return Optional.of(Long.parseLong(header.trim()));
        } catch (NumberFormatException exception) {
            return Optional.empty();
        }
    }
}
