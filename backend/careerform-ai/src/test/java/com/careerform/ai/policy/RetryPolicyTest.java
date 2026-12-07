package com.careerform.ai.policy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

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
    @DisplayName("음수 횟수나 음수 대기는 만들지 않는다")
    void rejectsNegativeValues() {
        assertThatThrownBy(() -> RetryPolicy.fixed(-1, Duration.ZERO)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> RetryPolicy.exponential(1, Duration.ofMillis(-1)))
            .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> RetryPolicy.exponential(1, null)).isInstanceOf(IllegalStateException.class);
    }
}
