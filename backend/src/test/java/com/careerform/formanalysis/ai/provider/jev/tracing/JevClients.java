package com.careerform.formanalysis.ai.provider.jev.tracing;

import java.time.Duration;
import java.util.Optional;

import com.careerform.ai.jev.JevClient;
import com.careerform.ai.jev.JevSettings;
import com.careerform.ai.jev.JevTransport;
import com.careerform.ai.policy.RetryPolicy;
import com.careerform.formanalysis.ai.provider.LocalModelCallLog;
import com.careerform.formanalysis.ai.provider.ModelCallMetricsObserver;
import com.careerform.monitoring.ExternalCallMetrics;
import com.careerform.monitoring.tracing.LangSmithTraceRecorder;

/** 테스트에서 운영과 같은 호출 기록·추적 구현을 붙인 JEV 클라이언트를 만든다. 없는 의존성은 null로 넘긴다. */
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
        LocalModelCallLog localDiagnostics
    ) {
        JevSettings settings = new JevSettings(apiKey, model, timeoutMs, minConfidence, dataPolicyReviewed,
            RetryPolicy.exponential(rateLimitRetries, Duration.ofMillis(500)), null, null);
        ModelCallMetricsObserver observer =
            new ModelCallMetricsObserver(Optional.ofNullable(metrics), Optional.ofNullable(localDiagnostics));
        return new JevClient(JevTransport.http(settings), settings, observer,
            new JevCallTracer(traces, tracingEnabled, model, minConfidence));
    }
}
