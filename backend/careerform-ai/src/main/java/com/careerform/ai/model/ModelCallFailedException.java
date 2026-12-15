package com.careerform.ai.model;

import java.time.Duration;
import java.util.Optional;

/** 공급자 호출이 실패했다. 실패 종류와 공급자가 알려 준 대기 시간을 함께 담는다. */
public final class ModelCallFailedException extends AnalysisFailedException {

    private final FailureKind kind;
    private final Duration retryAfter;

    public ModelCallFailedException(String message, FailureKind kind, Optional<Duration> retryAfter, Throwable cause) {
        super(message, cause);
        this.kind = kind;
        this.retryAfter = retryAfter.orElse(null);
    }

    public FailureKind kind() {
        return kind;
    }

    /** 공급자가 응답에 적어 준 대기 시간. 없으면 비어 있다. */
    public Optional<Duration> retryAfter() {
        return Optional.ofNullable(retryAfter);
    }
}
