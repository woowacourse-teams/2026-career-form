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
import com.careerform.ai.jev.JevClient;
import com.careerform.ai.jev.JevClient.Choice;
import com.careerform.ai.jev.JevClient.Judgement;
import com.careerform.ai.jev.JevExchange.Response;
import com.careerform.ai.model.TokenLimitExceededException;
import com.careerform.monitoring.ExternalCallMetrics;
import com.careerform.monitoring.tracing.LangSmithTraceRecorder;

/** JEV 호출 추적 훅의 앱 구현. 호출 내용을 폼 분석 어휘의 안전한 사본으로 바꿔 LangSmith에 남긴다. */
public final class JevCallTracer implements JevCallTracing {

    private static final Logger log = LoggerFactory.getLogger(JevClient.class);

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

    public record Traced<P>(P projection, LangSmithTraceRecorder.Trace trace) {
        static <P> Traced<P> none() {
            return new Traced<>(null, null);
        }
    }

    @Override
    public JevCallTracing.Trace beginChoose(Object state, Map<String, Choice> questions) {
        Traced<JevTraceProjection> traced = beginTrace(
            () -> JevTraceProjection.create(state, questions),
            JevTraceProjection::stage,
            JevTraceProjection::inputs
        );
        if (traced.trace() == null) {
            return JevCallTracing.Trace.NONE;
        }
        return new JevCallTracing.Trace() {
            @Override
            public void completeChoose(
                Response output,
                Map<String, String> selected,
                Integer httpStatus,
                RuntimeException failure
            ) {
                completeChooseTrace(traced, output, selected, httpStatus, failure);
            }
        };
    }

    @Override
    public JevCallTracing.Trace beginAnswer(Object state, Map<String, Choice> questions) {
        Traced<JevAnswerTraceProjection> traced = beginTrace(
            () -> new JevAnswerTraceProjection(state, questions),
            JevAnswerTraceProjection::stage,
            JevAnswerTraceProjection::inputs
        );
        if (traced.trace() == null) {
            return JevCallTracing.Trace.NONE;
        }
        return new JevCallTracing.Trace() {
            @Override
            public void completeAnswer(
                Response output,
                Map<String, Judgement> judgements,
                Integer httpStatus,
                RuntimeException failure
            ) {
                completeAnswerTrace(traced, output, judgements, httpStatus, failure);
            }
        };
    }

    <P> Traced<P> beginTrace(
        Supplier<P> projection,
        Function<P, String> stage,
        Function<P, Map<String, Object>> inputs
    ) {
        if (!tracingEnabled || traces == null) {
            return Traced.none();
        }
        try {
            P created = projection.get();
            return new Traced<>(created, traces.begin("jev", stage.apply(created), model, inputs.apply(created)));
        } catch (RuntimeException exception) {
            log.warn("JEV_TRACE_DROPPED reason=input_projection");
            return Traced.none();
        }
    }

    public void completeChooseTrace(
        Traced<JevTraceProjection> traced,
        Response output,
        Map<String, String> selected,
        Integer httpStatus,
        RuntimeException failure
    ) {
        if (traced.trace() == null) {
            return;
        }
        try {
            if (output == null) {
                traces.complete(traced.trace(), Map.of("outcome", "UNAVAILABLE"), Map.of(),
                    failureDiagnostic(failure, httpStatus), httpStatus);
                return;
            }
            JevTraceProjection projection = traced.projection();
            List<Map<String, Object>> answers = new ArrayList<>();
            output.answers().forEach((id, answer) -> answers.add(projection.answer(id, answer.choice(),
                answer.confidence(), answer.probabilities(), selected.get(id), minConfidence)));
            traces.complete(traced.trace(), Map.of("answers", List.copyOf(answers), "model", tracedModel(output)),
                Map.of("input_tokens", output.usage().inputTokens(), "output_tokens", output.usage().outputTokens()),
                null, httpStatus);
        } catch (RuntimeException exception) {
            traces.complete(traced.trace(), Map.of("projection", "OUTPUT_UNAVAILABLE"), Map.of(), null, httpStatus);
            log.warn("JEV_TRACE_DROPPED reason=output_projection");
        }
    }

    public void completeAnswerTrace(
        Traced<JevAnswerTraceProjection> traced,
        Response output,
        Map<String, Judgement> judgements,
        Integer httpStatus,
        RuntimeException failure
    ) {
        if (traced.trace() == null) {
            return;
        }
        try {
            Map<String, Number> usage = new LinkedHashMap<>();
            if (output != null && output.usage() != null) {
                Long inputTokens = JevCallRecorder.nonNegative(output.usage().inputTokens());
                Long outputTokens = JevCallRecorder.nonNegative(output.usage().outputTokens());
                if (inputTokens != null) {
                    usage.put("input_tokens", inputTokens);
                }
                if (outputTokens != null) {
                    usage.put("output_tokens", outputTokens);
                }
            }
            if (failure != null) {
                traces.complete(traced.trace(), Map.of("outcome", "UNAVAILABLE"), usage,
                    failureDiagnostic(failure, httpStatus), httpStatus);
                return;
            }
            List<Map<String, Object>> answers = new ArrayList<>();
            judgements.forEach((id, judgement) -> answers.add(traced.projection().answer(id, judgement)));
            traces.complete(traced.trace(), Map.of("answers", List.copyOf(answers), "model", tracedModel(output)),
                usage, null, httpStatus);
        } catch (RuntimeException exception) {
            log.warn("JEV_TRACE_DROPPED reason=output_projection");
        }
    }

    private String tracedModel(Response output) {
        return model.equals(output.model()) ? model : "UNRECOGNIZED_MODEL";
    }

    private static String failureDiagnostic(RuntimeException failure, Integer httpStatus) {
        if (failure instanceof TokenLimitExceededException) {
            return "TOKEN_LIMIT";
        }
        if (ExternalCallMetrics.isTimeout(failure)) {
            return "TIMEOUT";
        }
        if (httpStatus == null) {
            return "CONNECTION_NETWORK";
        }
        return httpStatus != 200 ? "HTTP_ERROR" : "INVALID_RESPONSE_DATA";
    }
}
