package com.careerform.evaluation.domain;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.careerform.evaluation.domain.CallKind.Stage;
import com.careerform.ai.observation.ModelCallRecording.Attempt;

/**
 * 저장하는 호출 결과 한 건. 실행·반복·사례·순서가 키이며 같은 키는 한 번만 저장한다.
 * 정답 비교에 쓴 답({@code observed})과 시간·토큰 원자료를 함께 둬서 나중에 다시 채점할 수 있다.
 * 칸 매핑의 {@code observed}는 정답 섹션으로 물은 답이고, {@code chained}는 실제 흐름처럼 모델이 분류한 섹션으로 물은 답이다.
 * 칸 매핑이 아니거나 이 답을 기록하기 전 결과면 {@code chained}는 null이다. 시간과 토큰에는 다시 물은 호출을 넣지 않는다.
 */
public record CallResultRecord(
    String runId,
    int repetition,
    String caseId,
    int order,
    CallKind kind,
    Stage stage,
    FailureKind failure,
    CallScore score,
    Map<String, ObservedItem> observed,
    long productCallNanos,
    List<Attempt> attempts,
    Instant recordedAt,
    AutofillCounts autofill,
    Map<String, ObservedItem> chained
) {

    public CallResultRecord {
        observed = Collections.unmodifiableMap(new LinkedHashMap<>(observed));
        attempts = List.copyOf(attempts);
        chained = chained == null ? null : Collections.unmodifiableMap(new LinkedHashMap<>(chained));
    }

    /** 모델이 분류한 섹션으로 물은 답이 없는 기록. */
    public CallResultRecord(
        String runId,
        int repetition,
        String caseId,
        int order,
        CallKind kind,
        Stage stage,
        FailureKind failure,
        CallScore score,
        Map<String, ObservedItem> observed,
        long productCallNanos,
        List<Attempt> attempts,
        Instant recordedAt,
        AutofillCounts autofill
    ) {
        this(runId, repetition, caseId, order, kind, stage, failure, score, observed, productCallNanos, attempts,
            recordedAt, autofill, null);
    }

    /** 자동기입 결과가 없는 기록(필드 매핑이 아니거나 확신도를 기록하기 전 결과). */
    public CallResultRecord(
        String runId,
        int repetition,
        String caseId,
        int order,
        CallKind kind,
        Stage stage,
        FailureKind failure,
        CallScore score,
        Map<String, ObservedItem> observed,
        long productCallNanos,
        List<Attempt> attempts,
        Instant recordedAt
    ) {
        this(runId, repetition, caseId, order, kind, stage, failure, score, observed, productCallNanos, attempts,
            recordedAt, null);
    }

    public static CallResultRecord of(
        String runId,
        int repetition,
        String caseId,
        int order,
        ExecutedCall executed,
        Instant recordedAt
    ) {
        CallResult result = executed.result();
        return new CallResultRecord(runId, repetition, caseId, order, result.kind(), result.stage(), result.failure(),
            result.score(), executed.observed(), executed.productCallNanos(), executed.attempts(), recordedAt,
            executed.autofill());
    }

    /** 모델이 분류한 섹션으로 물은 칸 답을 더한 사본. */
    public CallResultRecord withChained(Map<String, ObservedItem> answers) {
        return new CallResultRecord(runId, repetition, caseId, order, kind, stage, failure, score, observed,
            productCallNanos, attempts, recordedAt, autofill, answers);
    }

    public String key() {
        return key(repetition, caseId, order);
    }

    public static String key(int repetition, String caseId, int order) {
        return repetition + "/" + caseId + "/" + order;
    }

    public CallResult toCallResult() {
        return score == null ? CallResult.failed(kind, stage, failure, attempts.size())
            : CallResult.completed(kind, stage, score, attempts.size());
    }
}
