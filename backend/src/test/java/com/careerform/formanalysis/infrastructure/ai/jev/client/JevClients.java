package com.careerform.formanalysis.infrastructure.ai.jev.client;

import com.careerform.formanalysis.config.LocalLlmDiagnostics;
import com.careerform.monitoring.ExternalCallMetrics;
import com.careerform.monitoring.tracing.LangSmithTraceRecorder;
import java.util.Optional;

/** 테스트에서 JEV 클라이언트를 만든다. 없는 의존성은 null로 넘긴다. */
public final class JevClients {
    private JevClients() {
    }

    public static JevClient of(
        String apiKey, String model, int timeoutMs, double minConfidence, boolean dataPolicyReviewed
    ) {
        return of(apiKey, model, timeoutMs, minConfidence, dataPolicyReviewed, null, null, false, 2, null);
    }

    public static JevClient of(
        String apiKey,
        String model,
        int timeoutMs,
        double minConfidence,
        boolean dataPolicyReviewed,
        ExternalCallMetrics metrics,
        LangSmithTraceRecorder traces,
        boolean tracingEnabled,
        int rateLimitRetries,
        LocalLlmDiagnostics localDiagnostics
    ) {
        return new JevClient(apiKey, model, timeoutMs, minConfidence, dataPolicyReviewed, Optional.ofNullable(metrics),
            Optional.ofNullable(traces), tracingEnabled, rateLimitRetries, Optional.ofNullable(localDiagnostics));
    }
}
