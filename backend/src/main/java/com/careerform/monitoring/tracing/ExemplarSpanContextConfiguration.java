package com.careerform.monitoring.tracing;

import io.opentelemetry.api.trace.Span;
import io.prometheus.metrics.tracer.common.SpanContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 메트릭 견본(exemplar)에 현재 요청의 trace를 붙일 수 있게 Micrometer에 알려 준다.
 * OpenTelemetry Java agent가 애플리케이션의 opentelemetry-api를 자신의 tracer에 연결하므로
 * agent가 켜져 있으면 진입 span이 조회되고, 꺼져 있으면 견본 없이 동작한다.
 */
@Configuration
public class ExemplarSpanContextConfiguration {

    @Bean
    public SpanContext exemplarSpanContext() {
        return new CurrentSpanContext();
    }

    private static final class CurrentSpanContext implements SpanContext {

        @Override
        public String getCurrentTraceId() {
            Span span = Span.current();
            return span.getSpanContext().isValid() ? span.getSpanContext().getTraceId() : null;
        }

        @Override
        public String getCurrentSpanId() {
            Span span = Span.current();
            return span.getSpanContext().isValid() ? span.getSpanContext().getSpanId() : null;
        }

        @Override
        public boolean isCurrentSpanSampled() {
            Span span = Span.current();
            return span.getSpanContext().isValid() && span.getSpanContext().isSampled();
        }

        @Override
        public void markCurrentSpanAsExemplar() {
            // 모든 trace를 수집하므로 견본으로 쓰인 span을 따로 표시하지 않는다.
        }
    }
}
