package com.careerform.ai.observation;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.util.concurrent.TimeoutException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TimeoutsTest {

    @Test
    @DisplayName("원인 사슬 어디에든 시간 초과가 있으면 시간 초과로 본다")
    void findsTimeoutInCauseChain() {
        assertThat(Timeouts.isTimeout(new SocketTimeoutException())).isTrue();
        assertThat(Timeouts.isTimeout(new RuntimeException(new HttpTimeoutException("slow")))).isTrue();
        assertThat(Timeouts.isTimeout(new IllegalStateException(new RuntimeException(new TimeoutException())))).isTrue();
    }

    @Test
    @DisplayName("시간 초과가 없거나 예외가 없으면 아니다")
    void otherFailuresAreNotTimeouts() {
        assertThat(Timeouts.isTimeout(null)).isFalse();
        assertThat(Timeouts.isTimeout(new IllegalStateException("bad"))).isFalse();
    }

    @Test
    @DisplayName("원인 사슬이 자기 자신을 가리켜도 끝난다")
    void stopsOnCyclicCause() {
        RuntimeException first = new RuntimeException("first");
        RuntimeException second = new RuntimeException("second", first);
        first.initCause(second);

        assertThat(Timeouts.isTimeout(first)).isFalse();
    }
}
