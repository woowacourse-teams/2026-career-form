package com.careerform.ai.observation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.careerform.ai.observation.ModelCallObserver.Finished;
import com.careerform.ai.observation.ModelCallRecording.Attempt;
import com.careerform.ai.observation.ModelCallRecording.Outcome;

@DisplayName("ModelCall: 호출 하나의 시도 기록·지표·추적을 정해진 순서로 한 번 닫는다")
class ModelCallTest {

    private final List<String> events = new ArrayList<>();
    private final List<Finished> finished = new ArrayList<>();
    private final ModelCallObserver observer = new ModelCallObserver() {
        @Override
        public void started(String provider, String stage) {
            events.add("started:" + provider + ":" + stage);
        }

        @Override
        public void finished(Finished call) {
            events.add("finished");
            finished.add(call);
        }
    };

    @Test
    @DisplayName("성공하면 받아 둔 200 시도를 사용량과 함께 SUCCESS로 남기고, 지표 → 추적 순으로 닫는다")
    void succeedClosesInOrder() {
        List<Attempt> attempts = new ArrayList<>();

        ModelCallRecording.within(attempts::add, () -> {
            ModelCall<String> call = ModelCall.start(observer, "synthetic", "answer", "analysis");
            call.sending("Stage");
            call.responded(5L);
            call.received("output", 10L, 2L, "model-1");
            call.succeed(() -> events.add("trace"));
            call.fail(new IllegalStateException(), () -> events.add("trace-again"));
            return null;
        });

        assertThat(events).containsExactly("started:synthetic:Stage", "finished", "trace");
        assertThat(attempts).singleElement().satisfies(attempt -> {
            assertThat(attempt.operation()).isEqualTo("answer");
            assertThat(attempt.httpStatus()).isEqualTo(200);
            assertThat(attempt.outcome()).isEqualTo(Outcome.SUCCESS);
            assertThat(attempt.inputTokens()).isEqualTo(10L);
            assertThat(attempt.observedModel()).isEqualTo("model-1");
        });
        assertThat(finished).singleElement().satisfies(call -> {
            assertThat(call.operation()).isEqualTo("analysis");
            assertThat(call.called()).isTrue();
            assertThat(call.failure()).isNull();
            assertThat(call.observedModel()).isEqualTo("model-1");
        });
    }

    @Test
    @DisplayName("실패하면 받아 둔 200 시도를 INVALID_RESPONSE로 남기고, 보내기 전 실패는 called=false다")
    void failRecordsPendingAttemptAsInvalid() {
        List<Attempt> attempts = new ArrayList<>();
        IllegalStateException failure = new IllegalStateException();

        ModelCallRecording.within(attempts::add, () -> {
            ModelCall<String> call = ModelCall.start(observer, "synthetic", "choose", "analysis");
            call.sending("Stage");
            call.rejected(3L, 429, Outcome.HTTP_ERROR);
            call.responded(4L);
            call.fail(failure, () -> events.add("trace"));
            ModelCall.start(observer, "synthetic", "choose", "analysis").fail(failure, () -> { });
            return null;
        });

        assertThat(attempts).extracting(Attempt::httpStatus, Attempt::outcome)
            .containsExactly(org.assertj.core.groups.Tuple.tuple(429, Outcome.HTTP_ERROR),
                org.assertj.core.groups.Tuple.tuple(200, Outcome.INVALID_RESPONSE));
        assertThat(finished).extracting(Finished::called).containsExactly(true, false);
        assertThat(finished.getFirst().failure()).isSameAs(failure);
    }

    @Test
    @DisplayName("보내기 실패는 시간 초과·네트워크로 나눠 남기고 상태 코드를 지운다")
    void failedToSendClearsStatus() {
        List<Attempt> attempts = new ArrayList<>();

        ModelCallRecording.within(attempts::add, () -> {
            ModelCall<String> call = ModelCall.start(observer, "synthetic", "answer", "analysis");
            call.rejected(1L, 429, Outcome.HTTP_ERROR);
            assertThat(call.httpStatus()).isEqualTo(429);
            call.failedToSend(2L, new RuntimeException(new java.net.ConnectException()));
            assertThat(call.httpStatus()).isNull();
            return null;
        });

        assertThat(attempts).extracting(Attempt::outcome).containsExactly(Outcome.HTTP_ERROR, Outcome.NETWORK_ERROR);
    }
}
