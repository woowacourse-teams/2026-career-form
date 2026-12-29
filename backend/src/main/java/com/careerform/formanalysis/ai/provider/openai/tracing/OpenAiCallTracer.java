package com.careerform.formanalysis.ai.provider.openai.tracing;

import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ChatResponse;

import com.careerform.ai.openai.OpenAiCallTracing;
import com.careerform.ai.openai.OpenAiClient;
import com.careerform.monitoring.tracing.LangSmithTraceRecorder;

/** OpenAI 호출 추적 훅의 앱 구현. 입력과 출력을 폼 분석 어휘의 안전한 사본으로 바꿔 LangSmith에 남긴다. */
public final class OpenAiCallTracer implements OpenAiCallTracing {

    private static final Logger log = LoggerFactory.getLogger(OpenAiClient.class);

    private final LangSmithTraceRecorder traces;
    private final String requestedModel;

    public OpenAiCallTracer(LangSmithTraceRecorder traces, String requestedModel) {
        this.traces = traces;
        this.requestedModel = requestedModel;
    }

    @Override
    public Trace begin(String stage, String systemPrompt, Object input, Class<?> outputType, String sanitizedJson) {
        if (traces == null) {
            return Trace.NONE;
        }
        try {
            OpenAiTraceProjection projection = new OpenAiTraceProjection(systemPrompt, input, outputType, sanitizedJson);
            LangSmithTraceRecorder.Trace trace = traces.begin("openai", stage, requestedModel, projection.inputs());
            if (trace == null) {
                return Trace.NONE;
            }
            return new Trace() {
                @Override
                public void complete(
                    ChatResponse response,
                    RuntimeException failure,
                    String failureDiagnostic,
                    Integer httpStatus
                ) {
                    OpenAiCallTracer.this.complete(trace, projection, response, failure, failureDiagnostic, httpStatus);
                }
            };
        } catch (RuntimeException ignored) {
            log.warn("LANGSMITH_DROPPED reason=projection");
            return Trace.NONE;
        }
    }

    private void complete(
        LangSmithTraceRecorder.Trace trace,
        OpenAiTraceProjection projection,
        ChatResponse response,
        RuntimeException failure,
        String failureDiagnostic,
        Integer httpStatus
    ) {
        Map<String, Object> outputs = Map.of();
        Map<String, Number> usage = Map.of();
        try {
            usage = OpenAiTraceProjection.usage(response);
            if (failure == null) {
                outputs = projection.output(OpenAiClient.responseText(response), response, requestedModel);
            }
        } catch (RuntimeException ignored) {
            outputs = Map.of("projection", "OUTPUT_UNAVAILABLE");
        }
        traces.complete(trace, outputs, usage, failureDiagnostic, httpStatus);
    }
}
