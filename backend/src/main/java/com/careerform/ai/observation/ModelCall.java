package com.careerform.ai.observation;

import com.careerform.ai.observation.ModelCallObserver.Finished;
import com.careerform.ai.observation.ModelCallRecording.Attempt;
import com.careerform.ai.observation.ModelCallRecording.Outcome;

/**
 * 모델 호출 한 번의 기록을 맡는다. 클라이언트는 보내고 받은 사실만 알리고, 닫을 때는 이 객체가
 * 남은 HTTP 시도 → 지표({@link ModelCallObserver}) → 추적 순으로 한 번만 남긴다.
 * 본문은 다루지 않는다. 추적에 넘길 응답은 {@link #output()}으로 꺼낸다.
 *
 * @param <O> 해석한 응답 타입
 */
public final class ModelCall<O> {

    private final ModelCallObserver observer;
    private final String provider;
    private final String operation;
    private final String metricOperation;
    private final long startedAt = System.nanoTime();

    private boolean called;
    private Integer httpStatus;
    private Long pendingDuration;
    private O output;
    private Long inputTokens;
    private Long outputTokens;
    private String observedModel;
    private boolean closed;

    private ModelCall(ModelCallObserver observer, String provider, String operation, String metricOperation) {
        this.observer = observer == null ? ModelCallObserver.NONE : observer;
        this.provider = provider;
        this.operation = operation;
        this.metricOperation = metricOperation;
    }

    /**
     * @param operation HTTP 시도 기록에 남기는 이름
     * @param metricOperation 지표에 남기는 이름
     */
    public static <O> ModelCall<O> start(
        ModelCallObserver observer,
        String provider,
        String operation,
        String metricOperation
    ) {
        return new ModelCall<>(observer, provider, operation, metricOperation);
    }

    /** 공급자에 보내기 직전에 부른다. */
    public void sending(String stage) {
        observer.started(provider, stage);
        called = true;
    }

    /** 보내지 못했거나 응답을 다 받지 못한 시도. */
    public void failedToSend(long durationNanos, RuntimeException failure) {
        httpStatus = null;
        Outcome outcome = Timeouts.isTimeout(failure) ? Outcome.TIMEOUT : Outcome.NETWORK_ERROR;
        record(durationNanos, null, outcome, null, null, null);
    }

    /** 200이 아닌 응답을 받은 시도. 바로 남긴다. */
    public void rejected(long durationNanos, int status, Outcome outcome) {
        httpStatus = status;
        record(durationNanos, status, outcome, null, null, null);
    }

    /** 200 응답을 받은 시도. 쓸 수 있는 응답인지는 닫을 때 정해지므로 그때 남긴다. */
    public void responded(long durationNanos) {
        httpStatus = 200;
        pendingDuration = durationNanos;
    }

    /** 응답을 해석했다. 사용량과 모델 이름은 공급자가 알려 주지 않으면 null이다. */
    public void received(O response, Long inputTokens, Long outputTokens, String observedModel) {
        this.output = response;
        this.inputTokens = inputTokens;
        this.outputTokens = outputTokens;
        this.observedModel = observedModel;
    }

    public Integer httpStatus() {
        return httpStatus;
    }

    /** 해석한 응답. 해석 전에 실패했으면 null이다. */
    public O output() {
        return output;
    }

    /** 성공으로 닫는다. {@code trace}는 예외를 던지지 않아야 한다. */
    public void succeed(Runnable trace) {
        close(null, trace);
    }

    /** 실패로 닫는다. {@code trace}는 예외를 던지지 않아야 한다. */
    public void fail(RuntimeException failure, Runnable trace) {
        close(failure, trace);
    }

    private void close(RuntimeException failure, Runnable trace) {
        if (closed) {
            return;
        }
        closed = true;
        if (pendingDuration != null) {
            record(pendingDuration, 200, failure == null ? Outcome.SUCCESS : Outcome.INVALID_RESPONSE,
                inputTokens, outputTokens, observedModel);
        }
        observer.finished(new Finished(provider, metricOperation, System.nanoTime() - startedAt, called, failure,
            observedModel));
        trace.run();
    }

    private void record(long durationNanos, Integer status, Outcome outcome, Long input, Long out, String model) {
        ModelCallRecording.record(Attempt.of(provider, operation, durationNanos, status, outcome, input, out, model));
    }
}
