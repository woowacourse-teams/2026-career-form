package com.careerform.quality;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest;
import com.careerform.formanalysis.adapter.field.api.dto.response.FieldsAnalysisResponse;
import com.careerform.formanalysis.policy.application.routing.RouteKind;
import com.careerform.formanalysis.policy.application.routing.AnalysisRouteObserver;
import com.careerform.monitoring.ExternalCallMetrics;
import com.careerform.quality.service.QualityTaskQueue;
import com.careerform.quality.controller.QualityBodyAdvice;
import com.careerform.quality.filter.QualityObservationFilter;
import com.careerform.quality.domain.QualityRecord;
import com.careerform.quality.service.QualityScope;
import com.careerform.quality.repository.QualityStore;
import com.careerform.quality.service.QualityAiObserver;
import com.careerform.quality.service.QualityAsyncService;
import com.careerform.quality.service.QualityRegistration;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

@DisplayName("분석 응답 계약을 보존하는 HTTP 품질 관측")
class QualityHttpObservationTest {
    @org.junit.jupiter.api.extension.RegisterExtension
    final QualityTestRuntime runtime = new QualityTestRuntime();
    private final QualityStore store = mock(QualityStore.class);
    private final QualityCollectionService collector = new QualityCollectionService(store,
        Clock.fixed(Instant.parse("2030-01-01T00:00:00Z"), ZoneOffset.UTC), "test", "test-build");
    private final String request = """
        {"schemaVersion":2,"snapshotId":"sample","site":{"host":"example.test","pathPattern":"/synthetic"},
         "sections":[{"sectionId":"s1","fields":[{"candidateId":"f1","element":"input","control":"text","visibility":"visible"}]}]}
        """;

    @RestController
    static class Controller {
        @PostMapping("/api/v1/fields/analyze")
        FieldsAnalysisResponse analyze(@jakarta.validation.Valid @RequestBody FieldsAnalysisRequest request) {
            if (request.snapshotId().equals("fail")) { throw new IllegalStateException("synthetic failure"); }
            QualityScope.record(new AnalysisRouteObserver.Decision(AnalysisRouteObserver.Operation.FIELDS, RouteKind.GENERIC, false, null, null));
            var metrics = new ExternalCallMetrics(new SimpleMeterRegistry(), java.util.Optional.of(new QualityAiObserver()));
            metrics.record("openai", "analysis", 50_000_000, false, false);
            return FieldsAnalysisResponse.complete(request.snapshotId(), List.of());
        }
    }

    @Test
    void projectionCanRemainBlockedAfterHttpResponseCompletes() throws Exception {
        var entered = new java.util.concurrent.CountDownLatch(1);
        var release = new java.util.concurrent.CountDownLatch(1);
        when(store.insert(any())).thenReturn(true);
        try (var queue = new QualityTaskQueue(64, 4194304, 131072, java.time.Duration.ofSeconds(30), Clock.systemUTC(), new SimpleMeterRegistry())) {
            var service = new QualityAsyncService(new QualityRegistration(256, Clock.systemUTC(), new SimpleMeterRegistry()), queue, collector, null,
                capture -> {
                    entered.countDown();
                    try { release.await(); } catch (InterruptedException exception) { throw new IllegalStateException(exception); }
                    return capture.project();
                });
            var mvc = MockMvcBuilders.standaloneSetup(new Controller()).setControllerAdvice(new QualityBodyAdvice(service))
                .addFilters(new QualityObservationFilter(service)).build();
            try (var caller = java.util.concurrent.Executors.newSingleThreadExecutor()) {
                var response = caller.submit(() -> mvc.perform(post("/api/v1/fields/analyze").contentType(MediaType.APPLICATION_JSON).content(request))
                    .andExpect(status().isOk()).andExpect(jsonPath("snapshotId").value("sample")));
                try {
                    assertThat(entered.await(2, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
                    response.get(2, java.util.concurrent.TimeUnit.SECONDS);
                    assertThat(release.getCount()).isEqualTo(1);
                } finally { release.countDown(); }
            }
        }
    }

    @Test
    void returnsResponseWhileDatabaseWorkRemainsRunningUntilExplicitRelease() throws Exception {
        var entered = new java.util.concurrent.CountDownLatch(1);
        var release = new java.util.concurrent.CountDownLatch(1);
        var completed = new java.util.concurrent.CountDownLatch(1);
        org.mockito.Mockito.doAnswer(invocation -> {
            entered.countDown();
            try { release.await(); return true; }
            finally { completed.countDown(); }
        }).when(store).insert(any());
        var mvc = MockMvcBuilders.standaloneSetup(new Controller()).setControllerAdvice(new QualityBodyAdvice(runtime.service(collector, null)))
            .addFilters(new QualityObservationFilter(runtime.service(collector, null))).build();
        try {
            mvc.perform(post("/api/v1/fields/analyze").contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isOk()).andExpect(jsonPath("snapshotId").value("sample"));
            assertThat(entered.await(2, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            assertThat(completed.getCount()).isEqualTo(1);
        } finally { release.countDown(); }
        runtime.await();
    }

    @Test
    @DisplayName("응답 JSON을 바꾸지 않고 실제 AI 호출과 수집 건수를 기록한다")
    void preservesResponseAndObservesRealCalls() throws Exception {
        when(store.insert(any())).thenReturn(true);
        var mvc = MockMvcBuilders.standaloneSetup(new Controller())
            .setControllerAdvice(new QualityBodyAdvice(runtime.service(collector, null)))
            .addFilters(new QualityObservationFilter(runtime.service(collector, null))).build();
        mvc.perform(post("/api/v1/fields/analyze").contentType(MediaType.APPLICATION_JSON).content(request))
            .andExpect(status().isOk()).andExpect(jsonPath("snapshotId").value("sample"))
            .andExpect(jsonPath("quality").doesNotExist());
        var captured = org.mockito.ArgumentCaptor.forClass(QualityRecord.class);
        runtime.await();
        verify(store).insert(captured.capture());
        var event = (QualityCollectionService.RequestEvent) captured.getValue().payload();
        assertThat(event.counts().discovered()).isEqualTo(1);
        assertThat(event.calls()).containsExactly(new QualityCollectionService.AiCall("openai", "analysis", "success", 50));
        assertThat(captured.getValue().group().version()).contains("models=openai.analysis=UNKNOWN");
        assertThat(event.resultState()).isEqualTo("COMPLETE");
        assertThat(event.reasons()).containsEntry("MAPPING|NOT_MAPPED|TEXT", 1L);
        assertThat(QualityScope.current()).isEmpty();
    }

    @Test
    @DisplayName("품질 저장 실패가 분석 응답과 다음 요청의 scope를 오염시키지 않는다")
    void isolatesStorageFailure() throws Exception {
        when(store.insert(any())).thenThrow(new IllegalStateException("synthetic-store-failure"));
        var mvc = MockMvcBuilders.standaloneSetup(new Controller())
            .setControllerAdvice(new QualityBodyAdvice(runtime.service(collector, null)))
            .addFilters(new QualityObservationFilter(runtime.service(collector, null))).build();
        mvc.perform(post("/api/v1/fields/analyze").contentType(MediaType.APPLICATION_JSON).content(request))
            .andExpect(status().isOk());
        assertThat(QualityScope.current()).isEmpty();
    }

    @Test
    @DisplayName("잘못된 JSON도 결과 미관측 요청으로 수집한다")
    void recordsRejectedRequest() throws Exception {
        when(store.insert(any())).thenReturn(true);
        var mvc = MockMvcBuilders.standaloneSetup(new Controller())
            .setControllerAdvice(new QualityBodyAdvice(runtime.service(collector, null)))
            .addFilters(new QualityObservationFilter(runtime.service(collector, null))).build();
        mvc.perform(post("/api/v1/fields/analyze").contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().is4xxClientError());
        runtime.await();
        verify(store).insert(any());
        assertThat(QualityScope.current()).isEmpty();
    }

    @Test
    void recordsUnhandledFailureAsFiveHundred() throws Exception {
        when(store.insert(any())).thenReturn(true);
        var mvc = MockMvcBuilders.standaloneSetup(new Controller()).setControllerAdvice(new QualityBodyAdvice(runtime.service(collector, null)))
            .addFilters(new QualityObservationFilter(runtime.service(collector, null))).build();
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> mvc.perform(post("/api/v1/fields/analyze")
            .contentType(MediaType.APPLICATION_JSON).content(request.replace("sample", "fail"))))
            .isInstanceOf(jakarta.servlet.ServletException.class);
        var captured = org.mockito.ArgumentCaptor.forClass(QualityRecord.class);
        runtime.await();
        verify(store).insert(captured.capture());
        assertThat(((QualityCollectionService.RequestEvent) captured.getValue().payload()).status()).isEqualTo(500);
    }

    @Test
    void slowObservationCannotConsumeTheAnalysisResponseDeadline() {
        org.mockito.Mockito.doAnswer(invocation -> { Thread.sleep(4000); return true; }).when(store).insert(any());
        var mvc = MockMvcBuilders.standaloneSetup(new Controller()).setControllerAdvice(new QualityBodyAdvice(runtime.service(collector, null)))
            .addFilters(new QualityObservationFilter(runtime.service(collector, null))).build();
        org.junit.jupiter.api.Assertions.assertTimeout(java.time.Duration.ofSeconds(2), () -> {
            mvc.perform(post("/api/v1/fields/analyze").contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isOk()).andExpect(jsonPath("snapshotId").value("sample"));
        });
        assertThat(QualityScope.current()).isEmpty();
    }

    @Test
    void slowFallbackObservationPreservesRejectedResponseDeadline() {
        org.mockito.Mockito.doAnswer(invocation -> { Thread.sleep(4000); return true; }).when(store).insert(any());
        var mvc = MockMvcBuilders.standaloneSetup(new Controller()).setControllerAdvice(new QualityBodyAdvice(runtime.service(collector, null)))
            .addFilters(new QualityObservationFilter(runtime.service(collector, null))).build();
        org.junit.jupiter.api.Assertions.assertTimeout(java.time.Duration.ofSeconds(2), () -> {
            mvc.perform(post("/api/v1/fields/analyze").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().is4xxClientError());
        });
        assertThat(QualityScope.current()).isEmpty();
    }
}
