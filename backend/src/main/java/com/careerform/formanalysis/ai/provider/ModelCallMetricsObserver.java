package com.careerform.formanalysis.ai.provider;

import java.util.Optional;

import org.springframework.stereotype.Component;

import com.careerform.ai.observation.ModelCallObserver;
import com.careerform.monitoring.ExternalCallMetrics;
import com.careerform.monitoring.ExternalCallObserver.Context;

/**
 * 모델 호출 기록 포트를 앱의 외부 호출 지표와 로컬 진단 로그로 잇는다.
 * 지표 이름과 태그는 클라이언트가 직접 지표를 남기던 때와 같다.
 */
@Component
public final class ModelCallMetricsObserver implements ModelCallObserver {

    private final ExternalCallMetrics metrics;
    private final LocalModelCallLog localDiagnostics;

    public ModelCallMetricsObserver(Optional<ExternalCallMetrics> metrics, Optional<LocalModelCallLog> localDiagnostics) {
        this.metrics = metrics.orElse(null);
        this.localDiagnostics = localDiagnostics.orElse(null);
    }

    @Override
    public void started(String provider, String stage) {
        if (localDiagnostics != null) {
            localDiagnostics.start(provider, stage);
        }
    }

    @Override
    public void finished(Finished call) {
        if (localDiagnostics != null) {
            localDiagnostics.end(call.provider(), call.called(), call.durationNanos(), call.failure());
        }
        if (metrics != null) {
            metrics.record(call.provider(), call.operation(), call.durationNanos(), call.failure() != null,
                ExternalCallMetrics.isTimeout(call.failure()),
                Context.of(call.called(), ExternalCallMetrics.modelVersion(call.observedModel())));
        }
    }
}
