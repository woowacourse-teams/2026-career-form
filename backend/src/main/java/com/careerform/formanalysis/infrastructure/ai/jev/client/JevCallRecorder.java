package com.careerform.formanalysis.infrastructure.ai.jev.client;

import com.careerform.formanalysis.config.LocalLlmDiagnostics;
import com.careerform.formanalysis.infrastructure.ai.jev.client.JevWire.Call;
import com.careerform.formanalysis.infrastructure.ai.jev.client.JevWire.Usage;
import com.careerform.monitoring.ExternalCallMetrics;
import com.careerform.monitoring.ExternalCallObserver.Context;
import com.careerform.monitoring.ModelCallRecording;
import com.careerform.monitoring.ModelCallRecording.Attempt;
import com.careerform.monitoring.ModelCallRecording.Outcome;

/** 호출 지표, 진단, 시도 기록을 남긴다. */
public final class JevCallRecorder {

    private final ExternalCallMetrics metrics;
    private final LocalLlmDiagnostics localDiagnostics;

    public JevCallRecorder(ExternalCallMetrics metrics, LocalLlmDiagnostics localDiagnostics) {
        this.metrics = metrics;
        this.localDiagnostics = localDiagnostics;
    }

    public void markCalled(Call call, Object state) {
        if (localDiagnostics != null) {
            localDiagnostics.start("jev", state.getClass().getSimpleName());
        }
        call.called = true;
    }

    public void recordMetrics(Call call, RuntimeException failure) {
        if (localDiagnostics != null) {
            localDiagnostics.end("jev", call.called, call.startedAt, failure);
        }
        if (metrics != null) {
            String modelVersion = ExternalCallMetrics.modelVersion(call.output == null ? null : call.output.model());
            metrics.record("jev", "analysis", System.nanoTime() - call.startedAt,
                failure != null, ExternalCallMetrics.isTimeout(failure),
                Context.of(call.called, modelVersion));
        }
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
