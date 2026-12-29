package com.careerform.formanalysis.ai.analyzer.choice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import com.careerform.ai.model.AnalysisFailedException;
import com.careerform.ai.model.TokenLimitExceededException;

@DisplayName("분석 시한: 정한 시간 안에 끝나지 않은 일은 기다리지 않고 분석 실패로 돌린다")
class TimeBudgetTest {

    @Test
    @DisplayName("시한 안에 끝나면 결과를 그대로 돌려주고, 일이 던진 예외도 그대로 올린다")
    void returnsResultAndFailureAsIs() {
        TimeBudget budget = TimeBudget.of(Duration.ofSeconds(5));
        TokenLimitExceededException failure = new TokenLimitExceededException();

        assertThat(budget.call(() -> "답")).isEqualTo("답");
        assertThatThrownBy(() -> budget.call(() -> {
            throw failure;
        })).isSameAs(failure);
    }

    @Test
    @DisplayName("일에서 예상하지 못한 오류가 나면 시한까지 기다리지 않고 원인을 담아 바로 올린다")
    void raisesUnexpectedErrorWithCause() {
        AssertionError error = new AssertionError("깨진 상태");

        assertThatThrownBy(() -> TimeBudget.of(Duration.ofSeconds(5)).call(() -> {
            throw error;
        })).isInstanceOf(IllegalStateException.class).hasCause(error);
    }

    @Test
    @DisplayName("시한을 넘기면 일이 끝나기를 기다리지 않고 분석 실패로 돌린다")
    void failsWithoutWaitingPastLimit() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        long started = System.nanoTime();

        assertThatThrownBy(() -> TimeBudget.of(Duration.ofMillis(200)).call(() -> {
            awaitQuietly(release);
            return "늦은 답";
        })).isInstanceOf(AnalysisFailedException.class);

        release.countDown();
        assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofSeconds(3));
    }

    @Test
    @DisplayName("일은 다른 스레드에서 돌지만 요청 식별자는 넘겨받는다")
    void carriesLoggingContext() {
        MDC.put("requestId", "request-1");
        try {
            assertThat(TimeBudget.of(Duration.ofSeconds(5)).call(() -> MDC.get("requestId"))).isEqualTo("request-1");
        }
        finally {
            MDC.remove("requestId");
        }
    }

    @Test
    @DisplayName("시한이 없으면 부른 스레드에서 그대로 실행한다")
    void runsInlineWithoutLimit() {
        Thread caller = Thread.currentThread();

        assertThat(TimeBudget.unlimited().call(Thread::currentThread)).isSameAs(caller);
        assertThat(TimeBudget.of(Duration.ofSeconds(5)).call(Thread::currentThread)).isNotSameAs(caller);
    }

    @Test
    @DisplayName("0 이하의 시한은 만들 때 거부한다")
    void rejectsNonPositiveLimit() {
        assertThatThrownBy(() -> TimeBudget.of(Duration.ZERO)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("가장 느린 호출 하나보다 짧은 시한은 만들 때 거부한다. JEV 2초와 폴백 3초의 합 5초는 7초 안에 든다")
    void rejectsLimitShorterThanSlowestCall() {
        assertThat(TimeBudget.covering(Duration.ofSeconds(7), Duration.ofSeconds(5)).call(() -> "답")).isEqualTo("답");
        assertThat(TimeBudget.covering(Duration.ofSeconds(7), Duration.ofSeconds(7)).call(() -> "답")).isEqualTo("답");
        assertThatThrownBy(() -> TimeBudget.covering(Duration.ofSeconds(7), Duration.ofSeconds(8)))
            .isInstanceOf(IllegalStateException.class);
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await(10, TimeUnit.SECONDS);
        }
        catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }
}
