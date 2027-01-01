package com.careerform.quality.service.review;

import com.careerform.formanalysis.generic.field.application.port.FieldPolicies;

import io.micrometer.core.instrument.FunctionCounter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

/**
 * 검토 흐름이 기존 지표 수집 경로에 내보내는 지표 여섯 가지.
 * 횟수는 각 부품이 이미 세는 값을 읽기만 하고, 라벨에는 사이트나 칸을 가리키는 값을 쓰지 않는다.
 */
public final class ReviewMetrics {

    /** 칸 서명 계산과 정책 조회에 걸린 시간. 칸 매칭 요청마다 한 번 잰다. */
    public static final String LOOKUP = "career.form.review.lookup";
    /** 정책 사본에 올린 정책 수. */
    public static final String COPY_POLICIES = "career.form.review.copy.policies";
    /** 정책 사본에 올린 칸 수. */
    public static final String COPY_FIELDS = "career.form.review.copy.fields";
    /** 기록 대기열이 가득 차 버린 기록 수. */
    public static final String QUEUE_DROPPED = "career.form.review.queue.dropped";
    /** 다른 쓰기와 어긋나 버린 기록 수. */
    public static final String WRITE_DROPPED = "career.form.review.write.dropped";
    /** 주 공급자가 다 답하지 못해 관측하지 않고 넘긴 섹션 수. */
    public static final String SECTIONS_SKIPPED = "career.form.review.sections.skipped";
    /** 감시가 AI에 다시 물으며 부른 호출 수. */
    public static final String WATCH_CALLS = "career.form.review.watch.calls";

    private final Timer lookup;

    public ReviewMetrics(
        MeterRegistry registry,
        PolicyCopy copy,
        RecorderQueue queue,
        ObservationRecorder recorder,
        PolicyWatch watch
    ) {
        this.lookup = Timer.builder(LOOKUP).publishPercentiles(0.5, 0.95, 0.99).register(registry);
        Gauge.builder(COPY_POLICIES, copy, PolicyCopy::policies).register(registry);
        Gauge.builder(COPY_FIELDS, copy, PolicyCopy::fields).register(registry);
        FunctionCounter.builder(QUEUE_DROPPED, queue, RecorderQueue::dropped).register(registry);
        FunctionCounter.builder(WRITE_DROPPED, recorder, ObservationRecorder::droppedWrites).register(registry);
        FunctionCounter.builder(SECTIONS_SKIPPED, recorder, ObservationRecorder::skippedSections).register(registry);
        FunctionCounter.builder(WATCH_CALLS, watch, PolicyWatch::calls).register(registry);
    }

    /** 조회에 걸린 시간을 재는 정책 조회. 결과는 그대로 돌려준다. */
    public FieldPolicies timed(FieldPolicies policies) {
        return request -> lookup.record(() -> policies.lookUp(request));
    }
}
