package com.careerform.formanalysis.ai.provider.jev;

import static com.careerform.formanalysis.ai.provider.jev.ModelCircuitFakes.QUESTIONS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig.SlidingWindowType;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.common.retry.configuration.RetryConfigCustomizer;
import io.github.resilience4j.retry.RetryRegistry;
import io.github.resilience4j.springboot.circuitbreaker.autoconfigure.CircuitBreakerAutoConfiguration;
import io.github.resilience4j.springboot.retry.autoconfigure.RetryAutoConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.EnableAspectJAutoProxy;

import com.careerform.ai.model.FailureKind;
import com.careerform.ai.model.ModelCallFailedException;
import com.careerform.ai.model.TokenLimitExceededException;
import com.careerform.formanalysis.ai.provider.jev.ModelCircuitFakes.Provider;

@SpringBootTest(classes = JevCircuitModelTest.Config.class, properties =
    "resilience4j.retry.configs.model.interval-bi-function="
        + "com.careerform.formanalysis.ai.provider.jev.ModelCircuitFakes$NoWait")
@DisplayName("JEV 재시도·서킷·폴백: 거절당하면 한 번 더 보내고, 끝내 안 되면 Decider가 답하며, 서킷이 열리면 JEV를 건너뛴다")
class JevCircuitModelTest {

    @Autowired private JevCircuitModel model;
    @Autowired private CircuitBreakerRegistry circuits;
    @Autowired private RetryRegistry retries;
    @Autowired @Qualifier("jevProvider") private Provider jev;
    @Autowired @Qualifier("deciderProvider") private Provider decider;

    @BeforeEach
    void reset() {
        circuit(JevCircuitModel.CIRCUIT).reset();
        circuit(DeciderFallbackModel.CIRCUIT).reset();
        jev.reset();
        decider.reset();
    }

    @Test
    @DisplayName("JEV가 답하면 다시 보내지도 Decider를 부르지도 않는다")
    void answersFromJev() {
        assertThat(model.answer(Map.of(), QUESTIONS).get("q").choice()).isEqualTo("A");
        assertThat(model.choose(Map.of(), QUESTIONS)).containsEntry("q", "A");
        assertThat(jev.calls()).isEqualTo(2);
        assertThat(decider.calls()).isZero();
        assertThat(model.provider()).isEqualTo("jev");
    }

    @ParameterizedTest(name = "JEV {0} 한 번 뒤 성공")
    @DisplayName("한도 초과, 과부하, 서버 오류로 한 번 거절당하면 다시 보내 JEV가 답한다. 버튼 결정도 같다")
    @ValueSource(ints = {429, 529, 500, 503})
    void retriesOnceAfterRejection(int status) {
        jev.reject(status, 1);
        assertThat(model.answer(Map.of(), QUESTIONS).get("q").choice()).isEqualTo("A");
        jev.reject(status, 1);
        assertThat(model.choose(Map.of(), QUESTIONS)).containsEntry("q", "A");

        assertThat(jev.calls()).isEqualTo(4);
        assertThat(decider.calls()).isZero();
    }

    @ParameterizedTest(name = "JEV {0}")
    @DisplayName("다시 보내도 거절당하면 Decider가 같은 질문에 답한다. 폴백을 켠 환경에서는 한 번만 다시 보낸다")
    @ValueSource(ints = {429, 529, 500, 503})
    void fallsBackAfterRetry(int status) {
        jev.respond(status);

        assertThat(model.answer(Map.of(), QUESTIONS).get("q").choice()).isEqualTo("B");
        assertThat(jev.calls()).isEqualTo(2);
        assertThat(decider.calls()).isEqualTo(1);
    }

    @Test
    @DisplayName("답과 함께 실제로 답한 공급자를 알려 준다. Decider가 답했으면 JEV가 아니라 Decider다")
    void tellsWhoAnswered() {
        assertThat(model.answer(Map.of(), QUESTIONS).provider()).isEqualTo("jev");

        jev.respond(529);
        assertThat(model.answer(Map.of(), QUESTIONS).provider()).isEqualTo("perplexity");
        assertThat(model.provider()).isEqualTo("jev");
    }

    @Test
    @DisplayName("인증 실패는 다시 보내지 않고 바로 Decider가 답한다")
    void fallsBackWithoutRetryOnAccountFailure() {
        jev.respond(401);

        assertThat(model.choose(Map.of(), QUESTIONS)).containsEntry("q", "B");
        assertThat(jev.calls()).isEqualTo(1);
    }

    @Test
    @DisplayName("공급자가 알려 준 대기 시간이 1초를 넘으면 다시 보내지 않고 Decider가 답한다")
    void doesNotRetryWhenProviderAsksToWaitLong() {
        jev.respond(429);
        jev.retryAfter(Duration.ofSeconds(2));

        assertThat(model.answer(Map.of(), QUESTIONS).get("q").choice()).isEqualTo("B");
        assertThat(jev.calls()).isEqualTo(1);
    }

    @Test
    @DisplayName("요청 오류와 토큰 한도 초과는 다시 보내지도 Decider로 넘기지도 않고 서킷에도 세지 않는다")
    void keepsOurOwnFaults() {
        jev.respond(400);
        for (int count = 0; count < 10; count++) {
            assertThatThrownBy(() -> model.answer(Map.of(), QUESTIONS))
                .isInstanceOfSatisfying(ModelCallFailedException.class,
                    failure -> assertThat(failure.kind()).isEqualTo(FailureKind.BAD_REQUEST));
        }
        jev.respondTokenLimit();
        for (int count = 0; count < 10; count++) {
            assertThatThrownBy(() -> model.answer(Map.of(), QUESTIONS)).isInstanceOf(TokenLimitExceededException.class);
        }

        assertThat(decider.calls()).isZero();
        assertThat(jev.calls()).isEqualTo(20);
        assertThat(circuit(JevCircuitModel.CIRCUIT).getState()).isEqualTo(CircuitBreaker.State.CLOSED);
        assertThat(circuit(JevCircuitModel.CIRCUIT).getMetrics().getNumberOfFailedCalls()).isZero();
    }

    @Test
    @DisplayName("한도 초과는 Decider가 답하되 서킷에 세지 않는다")
    void doesNotCountRateLimit() {
        jev.respond(429);
        for (int count = 0; count < 10; count++) {
            model.answer(Map.of(), QUESTIONS);
        }

        assertThat(jev.calls()).isEqualTo(20);
        assertThat(circuit(JevCircuitModel.CIRCUIT).getState()).isEqualTo(CircuitBreaker.State.CLOSED);
    }

    @Test
    @DisplayName("서킷은 공급자에 보낸 시도 하나하나를 센다. 다시 보내 성공한 호출은 실패 1건과 성공 1건이다")
    void countsEachAttempt() {
        jev.reject(529, 1);
        model.answer(Map.of(), QUESTIONS);

        CircuitBreaker.Metrics metrics = circuit(JevCircuitModel.CIRCUIT).getMetrics();
        assertThat(metrics.getNumberOfFailedCalls()).isEqualTo(1);
        assertThat(metrics.getNumberOfSuccessfulCalls()).isEqualTo(1);
    }

    @Test
    @DisplayName("실패한 시도가 5건 쌓이면 열리고, 열린 동안 JEV를 부르지 않고 Decider가 답한다")
    void opensAndSkipsJev() {
        jev.respond(529);
        for (int count = 0; count < 3; count++) {
            model.answer(Map.of(), QUESTIONS);
        }
        assertThat(circuit(JevCircuitModel.CIRCUIT).getState()).isEqualTo(CircuitBreaker.State.OPEN);
        assertThat(jev.calls()).isEqualTo(5);

        jev.respond(200);
        assertThat(model.answer(Map.of(), QUESTIONS).get("q").choice()).isEqualTo("B");
        assertThat(model.choose(Map.of(), QUESTIONS)).containsEntry("q", "B");
        assertThat(jev.calls()).isEqualTo(5);
    }

    @Test
    @DisplayName("반열림에서 2건이 모두 성공하면 닫히고, 1건이라도 실패하면 다시 열린다")
    void judgesAgainOnTrialCalls() {
        circuit(JevCircuitModel.CIRCUIT).transitionToOpenState();
        circuit(JevCircuitModel.CIRCUIT).transitionToHalfOpenState();
        model.answer(Map.of(), QUESTIONS);
        model.answer(Map.of(), QUESTIONS);
        assertThat(circuit(JevCircuitModel.CIRCUIT).getState()).isEqualTo(CircuitBreaker.State.CLOSED);

        circuit(JevCircuitModel.CIRCUIT).transitionToOpenState();
        circuit(JevCircuitModel.CIRCUIT).transitionToHalfOpenState();
        model.answer(Map.of(), QUESTIONS);
        jev.respond(529);
        model.answer(Map.of(), QUESTIONS);
        assertThat(circuit(JevCircuitModel.CIRCUIT).getState()).isEqualTo(CircuitBreaker.State.OPEN);
    }

    @Test
    @DisplayName("Decider의 서킷이 열려 있으면 Decider를 부르지 않고 무응답 장애로 실패한다")
    void failsFastWhenDeciderCircuitIsOpen() {
        jev.respond(529);
        decider.respond(503);
        for (int count = 0; count < 3; count++) {
            assertThatThrownBy(() -> model.answer(Map.of(), QUESTIONS)).isInstanceOf(ModelCallFailedException.class);
        }
        assertThat(circuit(DeciderFallbackModel.CIRCUIT).getState()).isEqualTo(CircuitBreaker.State.OPEN);
        assertThat(decider.calls()).isEqualTo(5);

        assertThatThrownBy(() -> model.choose(Map.of(), QUESTIONS))
            .isInstanceOfSatisfying(ModelCallFailedException.class,
                failure -> assertThat(failure.kind()).isEqualTo(FailureKind.PROVIDER_UNREACHABLE));
        assertThat(decider.calls()).isEqualTo(5);
    }

    @Test
    @DisplayName("서킷 값은 설정 파일에서 온다: 60초 창, 5건, 50%, 열림 30초, 시험 2건, 느린 호출 JEV 1.5초·Decider 2.5초")
    void readsCircuitSettings() {
        CircuitBreakerConfig jevConfig = circuit(JevCircuitModel.CIRCUIT).getCircuitBreakerConfig();
        CircuitBreakerConfig deciderConfig = circuit(DeciderFallbackModel.CIRCUIT).getCircuitBreakerConfig();

        assertThat(jevConfig.getSlidingWindowType()).isEqualTo(SlidingWindowType.TIME_BASED);
        assertThat(jevConfig.getSlidingWindowSize()).isEqualTo(60);
        assertThat(jevConfig.getMinimumNumberOfCalls()).isEqualTo(5);
        assertThat(jevConfig.getFailureRateThreshold()).isEqualTo(50f);
        assertThat(jevConfig.getSlowCallRateThreshold()).isEqualTo(50f);
        assertThat(jevConfig.getPermittedNumberOfCallsInHalfOpenState()).isEqualTo(2);
        assertThat(jevConfig.getWaitIntervalFunctionInOpenState().apply(1)).isEqualTo(30_000L);
        assertThat(jevConfig.getSlowCallDurationThreshold()).isEqualTo(Duration.ofMillis(1500));
        assertThat(deciderConfig.getSlowCallDurationThreshold()).isEqualTo(Duration.ofMillis(2500));
        assertThat(deciderConfig.getMinimumNumberOfCalls()).isEqualTo(5);
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    @DisplayName("폴백 로그는 사유를 남기고, 서킷이 열려 부르지 않은 경우를 실패한 경우와 구분한다")
    void logsFallbackReason(CapturedOutput output) {
        jev.respond(529);
        model.answer(Map.of(), QUESTIONS);
        assertThat(output).contains("MODEL_FALLBACK from=jev to=perplexity reason=PROVIDER_REJECTED")
            .doesNotContain("reason=CIRCUIT_OPEN");

        circuit(JevCircuitModel.CIRCUIT).transitionToOpenState();
        model.choose(Map.of(), QUESTIONS);
        assertThat(output).contains("MODEL_FALLBACK from=jev to=perplexity reason=CIRCUIT_OPEN");
    }

    @Test
    @DisplayName("시도 횟수는 설정 파일에서 오고, 폴백을 켜면 JEV는 첫 시도와 재시도 1번이다")
    void readsRetrySettings() {
        assertThat(retries.retry(JevCircuitModel.CIRCUIT).getRetryConfig().getMaxAttempts()).isEqualTo(2);
        assertThat(retries.retry(DeciderFallbackModel.CIRCUIT).getRetryConfig().getMaxAttempts()).isEqualTo(2);
    }

    private CircuitBreaker circuit(String name) {
        return circuits.circuitBreaker(name);
    }

    @Configuration
    @EnableAspectJAutoProxy(proxyTargetClass = true)
    @ImportAutoConfiguration({CircuitBreakerAutoConfiguration.class, RetryAutoConfiguration.class})
    static class Config {

        @Bean
        Provider jevProvider() {
            return new Provider();
        }

        @Bean
        Provider deciderProvider() {
            return new Provider();
        }

        @Bean
        RetryConfigCustomizer jevRetriesOnceWithFallback() {
            return new FallbackConfiguration().jevRetriesOnceWithFallback();
        }

        @Bean
        DeciderFallbackModel deciderFallbackModel(@Qualifier("deciderProvider") Provider provider) {
            return new DeciderFallbackModel(ModelCircuitFakes.decider(provider));
        }

        @Bean
        JevCircuitModel jevCircuitModel(
            @Qualifier("jevProvider") Provider provider,
            Optional<DeciderFallbackModel> fallback
        ) {
            return new JevCircuitModel(ModelCircuitFakes.jev(provider), fallback);
        }
    }
}
