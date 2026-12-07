package com.careerform.formanalysis.ai.provider.jev.tracing;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.careerform.ai.jev.JevCallRecorder;
import com.careerform.ai.jev.JevCallTracing;
import com.careerform.ai.jev.JevClient.Choice;
import com.careerform.ai.jev.JevClient.Judgement;
import com.careerform.ai.jev.JevExchange.Response;
import com.careerform.monitoring.tracing.LangSmithTraceRecorder;

/**
 * JEV 호출 추적 훅의 앱 구현. 호출 내용을 폼 분석 어휘의 안전한 사본으로 바꿔 LangSmith에 남긴다.
 * 시작한 추적은 출력 투영에 실패해도 반드시 닫는다. 닫지 않으면 기록기의 동시 추적 자리가 돌아오지 않는다.
 */
public final class JevCallTracer implements JevCallTracing {

    private static final Logger log = LoggerFactory.getLogger(JevCallTracer.class);
    private static final Map<String, Object> OUTPUT_UNAVAILABLE = Map.of("projection", "OUTPUT_UNAVAILABLE");

    private final LangSmithTraceRecorder traces;
    private final boolean tracingEnabled;
    private final String model;
    private final double minConfidence;

    public JevCallTracer(LangSmithTraceRecorder traces, boolean tracingEnabled, String model, double minConfidence) {
        this.traces = traces;
        this.tracingEnabled = tracingEnabled;
        this.model = model;
        this.minConfidence = minConfidence;
    }

    @Override
    public Trace beginChoose(Object state, Map<String, Choice> questions) {
        Traced<JevTraceProjection> traced = beginTrace(
            () -> JevTraceProjection.create(state, questions),
            JevTraceProjection::stage,
            JevTraceProjection::inputs
        );
        return traced == null ? Trace.NONE : new ChooseTrace(traced);
    }

    @Override
    public Trace beginAnswer(Object state, Map<String, Choice> questions) {
        Traced<JevAnswerTraceProjection> traced = beginTrace(
            () -> new JevAnswerTraceProjection(state, questions),
            JevAnswerTraceProjection::stage,
            JevAnswerTraceProjection::inputs
        );
        return traced == null ? Trace.NONE : new AnswerTrace(traced);
    }

    /** 추적을 시작하지 않았으면(꺼짐, 기록기 없음, 자리 없음, 입력 투영 실패) null이다. */
    private <P> Traced<P> beginTrace(
        Supplier<P> projection,
        Function<P, String> stage,
        Function<P, Map<String, Object>> inputs
    ) {
        if (!tracingEnabled || traces == null) {
            return null;
        }
        try {
            P created = projection.get();
            LangSmithTraceRecorder.Trace trace = traces.begin("jev", stage.apply(created), model, inputs.apply(created));
            return trace == null ? null : new Traced<>(created, trace);
        }
        catch (RuntimeException exception) {
            log.warn("JEV_TRACE_DROPPED reason=input_projection");
            return null;
        }
    }

    private void completeChoose(
        Traced<JevTraceProjection> traced,
        Response output,
        Map<String, String> selected,
        String failureDiagnostic,
        Integer httpStatus
    ) {
        try {
            if (output == null) {
                traces.complete(traced.trace(), Map.of("outcome", "UNAVAILABLE"), Map.of(), failureDiagnostic, httpStatus);
                return;
            }
            List<Map<String, Object>> answers = new ArrayList<>();
            output.answers().forEach((id, answer) -> answers.add(traced.projection().answer(id, answer.choice(),
                answer.confidence(), answer.probabilities(), selected.get(id), minConfidence)));
            traces.complete(traced.trace(), Map.of("answers", List.copyOf(answers), "model", tracedModel(output)),
                Map.of("input_tokens", output.usage().inputTokens(), "output_tokens", output.usage().outputTokens()),
                null, httpStatus);
        }
        catch (RuntimeException exception) {
            closeUnavailable(traced, httpStatus);
        }
    }

    private void completeAnswer(
        Traced<JevAnswerTraceProjection> traced,
        Response output,
        Map<String, Judgement> judgements,
        RuntimeException failure,
        String failureDiagnostic,
        Integer httpStatus
    ) {
        try {
            Map<String, Number> usage = usage(output);
            if (failure != null) {
                traces.complete(traced.trace(), Map.of("outcome", "UNAVAILABLE"), usage, failureDiagnostic, httpStatus);
                return;
            }
            List<Map<String, Object>> answers = new ArrayList<>();
            judgements.forEach((id, judgement) -> answers.add(traced.projection().answer(id, judgement)));
            traces.complete(traced.trace(), Map.of("answers", List.copyOf(answers), "model", tracedModel(output)),
                usage, null, httpStatus);
        }
        catch (RuntimeException exception) {
            closeUnavailable(traced, httpStatus);
        }
    }

    /** 출력 투영이나 기록에 실패한 추적을 닫는다. 추적 실패가 호출 결과를 바꾸면 안 되므로 여기서 예외를 삼킨다. */
    private void closeUnavailable(Traced<?> traced, Integer httpStatus) {
        log.warn("JEV_TRACE_DROPPED reason=output_projection");
        try {
            traces.complete(traced.trace(), OUTPUT_UNAVAILABLE, Map.of(), null, httpStatus);
        }
        catch (RuntimeException ignored) {
            log.warn("JEV_TRACE_DROPPED reason=complete");
        }
    }

    private static Map<String, Number> usage(Response output) {
        Map<String, Number> usage = new LinkedHashMap<>();
        if (output == null || output.usage() == null) {
            return usage;
        }
        Long inputTokens = JevCallRecorder.nonNegative(output.usage().inputTokens());
        Long outputTokens = JevCallRecorder.nonNegative(output.usage().outputTokens());
        if (inputTokens != null) {
            usage.put("input_tokens", inputTokens);
        }
        if (outputTokens != null) {
            usage.put("output_tokens", outputTokens);
        }
        return usage;
    }

    private String tracedModel(Response output) {
        return model.equals(output.model()) ? model : "UNRECOGNIZED_MODEL";
    }

    private record Traced<P>(P projection, LangSmithTraceRecorder.Trace trace) {
    }

    private final class ChooseTrace implements Trace {
        private final Traced<JevTraceProjection> traced;

        private ChooseTrace(Traced<JevTraceProjection> traced) {
            this.traced = traced;
        }

        @Override
        public void completeChoose(
            Response output,
            Map<String, String> selected,
            RuntimeException failure,
            String failureDiagnostic,
            Integer httpStatus
        ) {
            JevCallTracer.this.completeChoose(traced, output, selected, failureDiagnostic, httpStatus);
        }
    }

    private final class AnswerTrace implements Trace {
        private final Traced<JevAnswerTraceProjection> traced;

        private AnswerTrace(Traced<JevAnswerTraceProjection> traced) {
            this.traced = traced;
        }

        @Override
        public void completeAnswer(
            Response output,
            Map<String, Judgement> judgements,
            RuntimeException failure,
            String failureDiagnostic,
            Integer httpStatus
        ) {
            JevCallTracer.this.completeAnswer(traced, output, judgements, failure, failureDiagnostic, httpStatus);
        }
    }
}
