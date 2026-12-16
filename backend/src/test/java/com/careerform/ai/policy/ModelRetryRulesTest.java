package com.careerform.ai.policy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.core.functions.Either;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.careerform.ai.model.ChoiceModel;
import com.careerform.ai.model.FailureKind;
import com.careerform.ai.model.ModelCallFailedException;
import com.careerform.ai.model.TokenLimitExceededException;

@DisplayName("모델 호출 재시도 규칙: 바로 돌아온 거절에만 다시 보내고, 공급자가 알려 준 대기 시간을 따른다")
class ModelRetryRulesTest {

    private final RetryableModelFailure retryable = new RetryableModelFailure();
    private final ModelRetryInterval interval = new ModelRetryInterval();

    @ParameterizedTest(name = "{0}: 다시 보냄 {1}")
    @CsvSource({
        "PROVIDER_REJECTED, true", "RATE_LIMITED, true",
        "PROVIDER_UNREACHABLE, false", "ACCOUNT, false", "BAD_REQUEST, false"
    })
    void retriesOnlyImmediateRejections(FailureKind kind, boolean expected) {
        assertThat(retryable.test(failure(kind, Optional.empty()))).isEqualTo(expected);
    }

    @Test
    @DisplayName("공급자가 알려 준 대기 시간이 1초를 넘으면 다시 보내지 않는다")
    void givesUpWhenProviderAsksToWaitLong() {
        assertThat(retryable.test(failure(FailureKind.RATE_LIMITED, Optional.of(Duration.ofSeconds(1))))).isTrue();
        assertThat(retryable.test(failure(FailureKind.RATE_LIMITED, Optional.of(Duration.ofMillis(1001))))).isFalse();
    }

    @Test
    @DisplayName("모델 호출 실패가 아닌 예외(서킷 열림, 토큰 한도 초과)는 다시 보내지 않는다")
    void doesNotRetryOtherExceptions() {
        CallNotPermittedException open =
            CallNotPermittedException.createCallNotPermittedException(CircuitBreaker.ofDefaults("jev"));

        assertThat(retryable.test(open)).isFalse();
        assertThat(retryable.test(new TokenLimitExceededException())).isFalse();
        assertThat(retryable.test(new IllegalStateException())).isFalse();
    }

    @Test
    @DisplayName("대기 시간은 공급자가 알려 준 값이 있으면 그대로, 없으면 0.5초와 1초를 기준으로 위아래 25% 안이다")
    void waitsAsToldOrBacksOff() {
        ModelCallFailedException told = failure(FailureKind.RATE_LIMITED, Optional.of(Duration.ofMillis(300)));
        assertThat(interval.apply(1, Either.left(told))).isEqualTo(300L);
        for (int count = 0; count < 200; count++) {
            assertThat(interval.apply(1, Either.left(failure(FailureKind.PROVIDER_REJECTED, Optional.empty()))))
                .isBetween(375L, 625L);
            assertThat(interval.apply(2, Either.left(failure(FailureKind.PROVIDER_REJECTED, Optional.empty()))))
                .isBetween(750L, 1250L);
        }
        assertThat(interval.apply(1, Either.left(new IllegalStateException()))).isBetween(375L, 625L);
    }

    @Test
    @DisplayName("스프링 빈을 거치지 않는 모델에도 같은 규칙을 코드로 씌운다")
    void retryingChoiceModelAppliesTheSameRules() {
        Retry retry = Retry.of("evaluation", RetryConfig.custom().maxAttempts(3)
            .retryOnException(retryable).intervalBiFunction((attempt, outcome) -> 1L).build());
        Scripted model = new Scripted();
        ChoiceModel retrying = new RetryingChoiceModel(model, retry);

        model.failures = 2;
        model.kind = FailureKind.PROVIDER_REJECTED;
        assertThat(retrying.answer(Map.of(), Map.of()).get("q").choice()).isEqualTo("A");
        assertThat(model.calls).isEqualTo(3);

        model.reset(FailureKind.RATE_LIMITED, 5);
        assertThatThrownBy(() -> retrying.choose(Map.of(), Map.of()))
            .isInstanceOfSatisfying(ModelCallFailedException.class,
                failure -> assertThat(failure.kind()).isEqualTo(FailureKind.RATE_LIMITED));
        assertThat(model.calls).isEqualTo(3);

        model.reset(FailureKind.BAD_REQUEST, 5);
        assertThatThrownBy(() -> retrying.answer(Map.of(), Map.of())).isInstanceOf(ModelCallFailedException.class);
        assertThat(model.calls).isEqualTo(1);
        assertThat(retrying.provider()).isEqualTo("fake");
        assertThat(retrying.model()).isEqualTo("fake-model");
    }

    private static ModelCallFailedException failure(FailureKind kind, Optional<Duration> retryAfter) {
        return new ModelCallFailedException("실패", kind, retryAfter, null);
    }

    /** 처음 몇 번은 정한 종류로 실패하고 그 뒤로는 A를 답한다. */
    private static final class Scripted implements ChoiceModel {

        private FailureKind kind;
        private int failures;
        private int calls;

        private void reset(FailureKind nextKind, int nextFailures) {
            kind = nextKind;
            failures = nextFailures;
            calls = 0;
        }

        private <T> T reply(Supplier<T> answer) {
            calls++;
            if (failures-- > 0) {
                throw failure(kind, Optional.empty());
            }
            return answer.get();
        }

        @Override
        public Answers answer(Object state, Map<String, Question> questions) {
            return reply(() -> new Answers(provider(), Map.of("q", Judgement.of("A", 0.9, Map.of()))));
        }

        @Override
        public Map<String, String> choose(Object state, Map<String, Question> questions) {
            return reply(() -> Map.of("q", "A"));
        }

        @Override
        public String provider() {
            return "fake";
        }

        @Override
        public String model() {
            return "fake-model";
        }
    }
}
