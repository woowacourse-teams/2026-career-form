package com.careerform.formanalysis.infrastructure.ai.jev.client;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.careerform.formanalysis.exception.TokenLimitExceeded;
import com.careerform.formanalysis.infrastructure.ai.jev.client.JevClient.Judgement;
import com.careerform.formanalysis.infrastructure.ai.jev.client.JevWire.Response;
import com.careerform.monitoring.ExternalCallMetrics;
import com.careerform.monitoring.tracing.LangSmithTraceRecorder;
import com.careerform.monitoring.tracing.LangSmithTraceRecorder.Trace;

/** 호출 내용을 안전한 사본으로 바꿔 추적에 남긴다. */
public final class JevCallTracer {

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

    public record Traced<P>(P projection, Trace trace) {
        static <P> Traced<P> none() {
            return new Traced<>(null, null);
        }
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
                answer.confidence(), answer.probabilities(), selected.get(id),
                projection.conflicts(id, selected.get(id)), minConfidence)));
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
        if (failure instanceof TokenLimitExceeded) {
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
