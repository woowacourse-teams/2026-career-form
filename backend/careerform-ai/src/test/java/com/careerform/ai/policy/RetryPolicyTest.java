package com.careerform.ai.policy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class RetryPolicyTest {

    @Test
    @DisplayName("지수 백오프는 시작값에서 두 배씩 늘리고 횟수를 다 쓰면 멈춘다")
    void exponentialDoublesUntilExhausted() {
        RetryPolicy policy = RetryPolicy.exponential(3, Duration.ofMillis(500));

        assertThat(policy.delayBefore(0)).contains(Duration.ofMillis(500));
        assertThat(policy.delayBefore(1)).contains(Duration.ofSeconds(1));
        assertThat(policy.delayBefore(2)).contains(Duration.ofSeconds(2));
        assertThat(policy.delayBefore(3)).isEmpty();
    }

    @Test
    @DisplayName("고정 대기는 같은 시간만 기다리고, 재시도 없음은 바로 멈춘다")
    void fixedAndNone() {
        RetryPolicy fixed = RetryPolicy.fixed(2, Duration.ofMillis(100));

        assertThat(fixed.delayBefore(0)).contains(Duration.ofMillis(100));
        assertThat(fixed.delayBefore(1)).contains(Duration.ofMillis(100));
        assertThat(fixed.delayBefore(2)).isEmpty();
        assertThat(RetryPolicy.none().delayBefore(0)).isEmpty();
    }

    @Test
    @DisplayName("선형 대기는 같은 양씩 늘린다")
    void linearAddsTheSameStep() {
        RetryPolicy policy = RetryPolicy.linear(3, Duration.ofMillis(500));

        assertThat(policy.delayBefore(0)).contains(Duration.ofMillis(500));
        assertThat(policy.delayBefore(1)).contains(Duration.ofSeconds(1));
        assertThat(policy.delayBefore(2)).contains(Duration.ofMillis(1500));
        assertThat(policy.delayBefore(3)).isEmpty();
    }

    @Test
    @DisplayName("지터를 넣은 지수 백오프는 0과 지수값(상한이 있으면 상한) 사이에서 고른다")
    void exponentialJitterStaysWithinBounds() {
        RetryPolicy capped = RetryPolicy.exponentialJitter(5, Duration.ofMillis(500), Duration.ofSeconds(1));
        RetryPolicy uncapped = RetryPolicy.exponentialJitter(5, Duration.ofMillis(500), null);

        for (int sample = 0; sample < 200; sample++) {
            assertThat(capped.delayBefore(0).orElseThrow()).isBetween(Duration.ZERO, Duration.ofMillis(500));
            assertThat(capped.delayBefore(4).orElseThrow()).isBetween(Duration.ZERO, Duration.ofSeconds(1));
            assertThat(uncapped.delayBefore(4).orElseThrow()).isBetween(Duration.ZERO, Duration.ofSeconds(8));
        }
        assertThat(capped.delayBefore(5)).isEmpty();
    }

    @Test
    @DisplayName("Retry-After를 따르면 헤더 값을 쓰고, 없으면 원래 정책을 쓰며, 횟수는 원래 정책을 따른다")
    void honorRetryAfterUsesHeaderWithinFallbackCount() {
        RetryPolicy fallback = RetryPolicy.fixed(1, Duration.ofMillis(100));
        RetryPolicy policy = RetryPolicy.honorRetryAfter(fallback);

        assertThat(policy.delayBefore(0, Optional.of(Duration.ofSeconds(3)))).contains(Duration.ofSeconds(3));
        assertThat(policy.delayBefore(0, Optional.empty())).contains(Duration.ofMillis(100));
        assertThat(policy.delayBefore(1, Optional.of(Duration.ofSeconds(3)))).isEmpty();
        assertThat(fallback.delayBefore(0, Optional.of(Duration.ofSeconds(3)))).contains(Duration.ofMillis(100));
    }

    @Test
    @DisplayName("Retry-After 헤더는 초와 HTTP 날짜를 읽고, 지난 시각은 0, 읽을 수 없으면 빈 값이다")
    void parsesRetryAfterHeader() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-07T00:00:00Z"), ZoneOffset.UTC);

        assertThat(RetryPolicy.retryAfter("7", clock)).contains(Duration.ofSeconds(7));
        assertThat(RetryPolicy.retryAfter("Mon, 07 Dec 2026 00:00:30 GMT", clock)).contains(Duration.ofSeconds(30));
        assertThat(RetryPolicy.retryAfter("Sun, 06 Dec 2026 23:00:00 GMT", clock)).contains(Duration.ZERO);
        assertThat(RetryPolicy.retryAfter("-1", clock)).isEmpty();
        assertThat(RetryPolicy.retryAfter("soon", clock)).isEmpty();
        assertThat(RetryPolicy.retryAfter(null, clock)).isEmpty();
    }

    @Test
    @DisplayName("음수 횟수나 음수 대기는 만들지 않는다")
    void rejectsNegativeValues() {
        assertThatThrownBy(() -> RetryPolicy.fixed(-1, Duration.ZERO)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> RetryPolicy.exponential(1, Duration.ofMillis(-1)))
            .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> RetryPolicy.exponential(1, null)).isInstanceOf(IllegalStateException.class);
    }
}
