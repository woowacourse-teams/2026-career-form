package com.careerform.ai.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@DisplayName("공통 실패 분류: 종류마다 재시도, 폴백, 서킷 집계 여부가 정해져 있다")
class FailureKindTest {

    @ParameterizedTest(name = "{0}: 재시도 {1}, 폴백 {2}, 서킷 집계 {3}")
    @CsvSource({
        "PROVIDER_REJECTED, true, true, true",
        "PROVIDER_UNREACHABLE, false, true, true",
        "RATE_LIMITED, true, true, false",
        "ACCOUNT, false, true, true",
        "BAD_REQUEST, false, false, false"
    })
    void rulesPerKind(FailureKind kind, boolean retryable, boolean fallbackTarget, boolean countsForCircuit) {
        assertThat(kind.retryable()).isEqualTo(retryable);
        assertThat(kind.fallbackTarget()).isEqualTo(fallbackTarget);
        assertThat(kind.countsForCircuit()).isEqualTo(countsForCircuit);
    }

    @Test
    @DisplayName("모델 호출 실패는 종류, 대기 힌트, 원인을 담고 분석 실패로도 잡힌다")
    void failureCarriesKindHintAndCause() {
        IllegalStateException cause = new IllegalStateException();
        ModelCallFailedException failure = new ModelCallFailedException("실패", FailureKind.RATE_LIMITED,
            Optional.of(Duration.ofSeconds(2)), cause);

        assertThat(failure.kind()).isEqualTo(FailureKind.RATE_LIMITED);
        assertThat(failure.retryAfter()).contains(Duration.ofSeconds(2));
        assertThat(failure).hasCause(cause).isInstanceOf(AnalysisFailedException.class);
    }
}
