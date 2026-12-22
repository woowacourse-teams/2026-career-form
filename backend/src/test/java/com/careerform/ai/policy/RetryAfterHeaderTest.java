package com.careerform.ai.policy;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpHeaders;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("공급자가 알려 준 대기 시간 읽기")
class RetryAfterHeaderTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-15T00:00:00Z"), ZoneOffset.UTC);

    @Test
    @DisplayName("retry-after-ms가 있으면 Retry-After보다 먼저 읽는다")
    void prefersMillis() {
        assertThat(RetryAfterHeader.read(headers(Map.of("retry-after-ms", "250", "Retry-After", "3")), CLOCK))
            .contains(Duration.ofMillis(250));
        assertThat(RetryAfterHeader.read(headers(Map.of("Retry-After", "3")), CLOCK)).contains(Duration.ofSeconds(3));
        assertThat(RetryAfterHeader.read(headers(Map.of()), CLOCK)).isEmpty();
    }

    @Test
    @DisplayName("Retry-After는 초와 HTTP 날짜를 읽고, 지난 시각은 0, 읽을 수 없으면 빈 값이다")
    void readsSecondsOrDate() {
        assertThat(RetryAfterHeader.secondsOrDate("2", CLOCK)).contains(Duration.ofSeconds(2));
        assertThat(RetryAfterHeader.secondsOrDate("Tue, 15 Dec 2026 00:00:05 GMT", CLOCK))
            .contains(Duration.ofSeconds(5));
        assertThat(RetryAfterHeader.secondsOrDate("Mon, 14 Dec 2026 00:00:00 GMT", CLOCK)).contains(Duration.ZERO);
        assertThat(RetryAfterHeader.secondsOrDate("soon", CLOCK)).isEmpty();
        assertThat(RetryAfterHeader.secondsOrDate(" ", CLOCK)).isEmpty();
        assertThat(RetryAfterHeader.secondsOrDate(null, CLOCK)).isEmpty();
    }

    @Test
    @DisplayName("retry-after-ms는 밀리초로 읽고, 숫자가 아니면 빈 값이다")
    void readsMillis() {
        assertThat(RetryAfterHeader.millis(" 0 ")).contains(Duration.ZERO);
        assertThat(RetryAfterHeader.millis("soon")).isEmpty();
        assertThat(RetryAfterHeader.millis("99999999999999999999")).isEmpty();
        assertThat(RetryAfterHeader.millis(null)).isEmpty();
    }

    private static HttpHeaders headers(Map<String, String> values) {
        Map<String, List<String>> multi = new java.util.LinkedHashMap<>();
        values.forEach((name, value) -> multi.put(name, List.of(value)));
        return HttpHeaders.of(multi, (name, value) -> true);
    }
}
