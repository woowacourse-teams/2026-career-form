package com.careerform.formanalysis.ai.provider.jev;

import static com.careerform.formanalysis.ai.provider.jev.ModelCircuitFakes.QUESTIONS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import java.util.Optional;

import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.springboot.circuitbreaker.autoconfigure.CircuitBreakerAutoConfiguration;
import io.github.resilience4j.springboot.retry.autoconfigure.RetryAutoConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.EnableAspectJAutoProxy;

import com.careerform.ai.model.FailureKind;
import com.careerform.ai.model.ModelCallFailedException;
import com.careerform.formanalysis.ai.provider.jev.ModelCircuitFakes.Provider;

@SpringBootTest(classes = JevCircuitModelWithoutFallbackTest.Config.class, properties =
    "resilience4j.retry.configs.model.interval-bi-function="
        + "com.careerform.formanalysis.ai.provider.jev.ModelCircuitFakes$NoWait")
@DisplayName("폴백이 꺼진 JEV 서킷: 실패를 그대로 올리고, 열리면 JEV를 부르지 않고 실패한다")
class JevCircuitModelWithoutFallbackTest {

    @Autowired private JevCircuitModel model;
    @Autowired private CircuitBreakerRegistry circuits;
    @Autowired private Provider jev;

    @BeforeEach
    void reset() {
        circuits.circuitBreaker(JevCircuitModel.CIRCUIT).reset();
        jev.reset();
    }

    @Test
    @DisplayName("폴백이 없으면 두 번 더 보내 보고, 그래도 거절당하면 종류를 담은 모델 호출 실패로 올린다")
    void raisesJevFailureAfterTwoRetries() {
        jev.respond(529);

        assertThatThrownBy(() -> model.answer(Map.of(), QUESTIONS))
            .isInstanceOfSatisfying(ModelCallFailedException.class,
                failure -> assertThat(failure.kind()).isEqualTo(FailureKind.PROVIDER_REJECTED));
        assertThat(jev.calls()).isEqualTo(3);
    }

    @Test
    @DisplayName("두 번 거절당한 뒤 세 번째에 답하면 그 답을 돌려준다")
    void answersOnThirdAttempt() {
        jev.reject(503, 2);

        assertThat(model.answer(Map.of(), QUESTIONS).get("q").choice()).isEqualTo("A");
        assertThat(jev.calls()).isEqualTo(3);
    }

    @Test
    @DisplayName("서킷이 열리면 JEV를 부르지 않고 무응답 장애로 실패한다")
    void failsFastWhileOpen() {
        jev.respond(529);
        for (int count = 0; count < 5; count++) {
            assertThatThrownBy(() -> model.answer(Map.of(), QUESTIONS)).isInstanceOf(ModelCallFailedException.class);
        }

        assertThatThrownBy(() -> model.choose(Map.of(), QUESTIONS))
            .isInstanceOfSatisfying(ModelCallFailedException.class,
                failure -> assertThat(failure.kind()).isEqualTo(FailureKind.PROVIDER_UNREACHABLE));
        assertThat(jev.calls()).isEqualTo(5);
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
        JevCircuitModel jevCircuitModel(Provider provider) {
            return new JevCircuitModel(ModelCircuitFakes.jev(provider), Optional.empty());
        }
    }
}
