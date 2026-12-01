package com.careerform.monitoring.tracing;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import io.micrometer.core.instrument.Clock;
import io.micrometer.core.instrument.Timer;
import io.micrometer.prometheusmetrics.PrometheusConfig;
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanContext;
import io.opentelemetry.api.trace.TraceFlags;
import io.opentelemetry.api.trace.TraceState;
import io.opentelemetry.context.Scope;
import io.prometheus.metrics.model.registry.PrometheusRegistry;
import org.junit.jupiter.api.Test;

class ExemplarSpanContextConfigurationTest {

    private static final String OPEN_METRICS = "application/openmetrics-text; version=1.0.0; charset=utf-8";
    private static final String TRACE_ID = "0af7651916cd43dd8448eb211c80319c";
    private static final String SPAN_ID = "b7ad6b7169203331";

    private final ExemplarSpanContextConfiguration configuration = new ExemplarSpanContextConfiguration();

    @Test
    void reportsNoTraceWithoutActiveSpan() {
        assertThat(configuration.exemplarSpanContext().getCurrentTraceId()).isNull();
        assertThat(configuration.exemplarSpanContext().getCurrentSpanId()).isNull();
        assertThat(configuration.exemplarSpanContext().isCurrentSpanSampled()).isFalse();
    }

    @Test
    void reportsTheActiveSampledSpan() {
        try (Scope ignored = span(TraceFlags.getSampled()).makeCurrent()) {
            assertThat(configuration.exemplarSpanContext().getCurrentTraceId()).isEqualTo(TRACE_ID);
            assertThat(configuration.exemplarSpanContext().getCurrentSpanId()).isEqualTo(SPAN_ID);
            assertThat(configuration.exemplarSpanContext().isCurrentSpanSampled()).isTrue();
        }
    }

    @Test
    void attachesTheActiveTraceToRequestDurationBuckets() {
        PrometheusMeterRegistry registry = new PrometheusMeterRegistry(
            PrometheusConfig.DEFAULT, new PrometheusRegistry(), Clock.SYSTEM, configuration.exemplarSpanContext());
        Timer timer = Timer.builder("synthetic.requests").publishPercentileHistogram().register(registry);

        try (Scope ignored = span(TraceFlags.getSampled()).makeCurrent()) {
            timer.record(Duration.ofMillis(120));
        }

        assertThat(registry.scrape(OPEN_METRICS))
            .contains("trace_id=\"" + TRACE_ID + "\"", "span_id=\"" + SPAN_ID + "\"");
    }

    @Test
    void recordsNoExemplarForUnsampledOrMissingSpans() {
        PrometheusMeterRegistry registry = new PrometheusMeterRegistry(
            PrometheusConfig.DEFAULT, new PrometheusRegistry(), Clock.SYSTEM, configuration.exemplarSpanContext());
        Timer timer = Timer.builder("synthetic.requests").publishPercentileHistogram().register(registry);

        timer.record(Duration.ofMillis(120));
        try (Scope ignored = span(TraceFlags.getDefault()).makeCurrent()) {
            timer.record(Duration.ofMillis(120));
        }

        assertThat(registry.scrape(OPEN_METRICS)).contains("synthetic_requests_seconds_count")
            .doesNotContain("trace_id");
    }

    private static Span span(TraceFlags flags) {
        return Span.wrap(SpanContext.create(TRACE_ID, SPAN_ID, flags, TraceState.getDefault()));
    }
}
