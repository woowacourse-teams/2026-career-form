package com.careerform.ai.jev;

import lombok.RequiredArgsConstructor;

import com.careerform.ai.jev.JevExchange.Call;
import com.careerform.ai.jev.JevExchange.Usage;
import com.careerform.ai.observation.ModelCallObserver;
import com.careerform.ai.observation.ModelCallObserver.Finished;
import com.careerform.ai.observation.ModelCallRecording;
import com.careerform.ai.observation.ModelCallRecording.Attempt;
import com.careerform.ai.observation.ModelCallRecording.Outcome;

/** 호출 시작·끝을 기록 포트로 넘기고, HTTP 시도를 실행 범위 기록기로 넘긴다. */
@RequiredArgsConstructor
public final class JevCallRecorder {

    private final ModelCallObserver observer;

    public void markCalled(Call call, Object state) {
        observer.started("jev", state.getClass().getSimpleName());
        call.called = true;
    }

    public void recordMetrics(Call call, RuntimeException failure) {
        observer.finished(new Finished("jev", "analysis", System.nanoTime() - call.startedAt, call.called, failure,
            call.output == null ? null : call.output.model()));
    }

    /** 200 응답의 기록. 응답이 쓸 수 없어도 공급자가 알려 준 사용량은 남긴다. */
    public static void finishAttempt(String operation, Call call, boolean success) {
        if (call.sent == null || call.sent.response().statusCode() != 200) {
            return;
        }
        Usage usage = call.output == null ? null : call.output.usage();
        Outcome outcome = success
            ? Outcome.SUCCESS
            : Outcome.INVALID_RESPONSE;
        recordAttempt(
            operation,
            call.sent.durationNanos(),
            200,
            outcome,
            usage == null ? null : nonNegative(usage.inputTokens()),
            usage == null ? null : nonNegative(usage.outputTokens()),
            call.output == null ? null : call.output.model()
        );
    }

    public static void recordAttempt(
        String operation,
        long durationNanos,
        Integer status,
        Outcome outcome,
        Long inputTokens,
        Long outputTokens,
        String observedModel
    ) {
        ModelCallRecording.record(Attempt.of(
            "jev", operation, durationNanos, status, outcome, inputTokens, outputTokens, observedModel));
    }

    public static Long nonNegative(Long value) {
        return value == null || value < 0 ? null : value;
    }
}
