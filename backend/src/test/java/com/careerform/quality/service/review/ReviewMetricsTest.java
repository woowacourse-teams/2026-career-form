package com.careerform.quality.service.review;

import static com.careerform.quality.service.review.ReviewScenario.BIRTH;
import static com.careerform.quality.service.review.ReviewScenario.COMPANY;
import static com.careerform.quality.service.review.ReviewScenario.DEPARTMENT;
import static com.careerform.quality.service.review.ReviewScenario.FORM;
import static com.careerform.quality.service.review.ReviewScenario.SITE;
import static com.careerform.quality.service.review.ReviewScenario.WATCH_CALLS;
import static com.careerform.quality.service.review.ReviewScenario.answers;
import static com.careerform.quality.service.review.ReviewScenario.reasked;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.careerform.formanalysis.generic.field.application.port.FieldPolicies;
import com.careerform.formanalysis.generic.field.domain.FieldMapping;
import com.careerform.quality.dto.request.ReviewDecisionRequest;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

@DisplayName("검토 흐름 지표 여섯 가지")
class ReviewMetricsTest {

    private final ReviewScenario scenario = ReviewScenario.loaded();
    private final MeterRegistry registry = new SimpleMeterRegistry();
    private final ReviewMetrics metrics = new ReviewMetrics(registry, scenario.copy(), scenario.queue(),
        scenario.recorder(), scenario.watch());

    @AfterEach
    void stop() {
        scenario.close();
    }

    @Test
    @DisplayName("아무 일도 없을 때 여섯 지표가 모두 0으로 나온다")
    void registersEveryMeterAtZero() {
        assertThat(registry.get(ReviewMetrics.LOOKUP).timer().count()).isZero();
        assertThat(registry.get(ReviewMetrics.COPY_POLICIES).gauge().value()).isZero();
        assertThat(registry.get(ReviewMetrics.COPY_FIELDS).gauge().value()).isZero();
        assertThat(registry.get(ReviewMetrics.QUEUE_DROPPED).functionCounter().count()).isZero();
        assertThat(registry.get(ReviewMetrics.WRITE_DROPPED).functionCounter().count()).isZero();
        assertThat(registry.get(ReviewMetrics.SECTIONS_SKIPPED).functionCounter().count()).isZero();
        assertThat(registry.get(ReviewMetrics.WATCH_CALLS).functionCounter().count()).isZero();
    }

    @Test
    @DisplayName("칸 서명 계산과 정책 조회에 걸린 시간을 재고 조회 결과는 그대로 돌려준다")
    void timesLookupAndKeepsItsResult() {
        scenario.ripen();
        decide();
        FieldPolicies timed = metrics.timed(scenario.copy());

        assertThat(timed.lookUp(FORM).decisions()).isEqualTo(scenario.copy().lookUp(FORM).decisions());
        assertThat(timed.lookUp(FORM).decidedCandidateIds()).isNotEmpty();

        assertThat(registry.get(ReviewMetrics.LOOKUP).timer().count()).isEqualTo(2);
    }

    @Test
    @DisplayName("정책 사본에 올린 정책 수와 칸 수가 나온다")
    void showsPoliciesAndFieldsInTheCopy() {
        scenario.ripen();
        decide();

        assertThat(registry.get(ReviewMetrics.COPY_POLICIES).gauge().value()).isEqualTo(1);
        assertThat(registry.get(ReviewMetrics.COPY_FIELDS).gauge().value()).isEqualTo(scenario.copy().fields())
            .isPositive();
    }

    @Test
    @DisplayName("기록 대기열이 가득 차 버린 기록이 하나 늘면 지표도 1 는다")
    void countsRecordsDroppedByTheFullQueue() throws InterruptedException {
        RecorderQueue small = new RecorderQueue(1);
        MeterRegistry own = new SimpleMeterRegistry();
        new ReviewMetrics(own, scenario.copy(), small, scenario.recorder(), scenario.watch());
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        try {
            small.offer(() -> {
                started.countDown();
                awaitQuietly(release);
            });
            assertThat(started.await(3, TimeUnit.SECONDS)).isTrue();

            assertThat(small.offer(() -> { })).isTrue();
            assertThat(small.offer(() -> { })).isFalse();

            assertThat(own.get(ReviewMetrics.QUEUE_DROPPED).functionCounter().count()).isEqualTo(1);
        }
        finally {
            release.countDown();
            small.close();
        }
    }

    @Test
    @DisplayName("다른 쓰기와 다섯 번 어긋나 버린 기록이 하나 늘면 지표도 1 는다")
    void countsRecordsDroppedAfterWriteConflicts() {
        scenario.observe(answers().build());
        scenario.store().conflictObservationWrites(5);

        scenario.observe(answers().build());

        assertThat(registry.get(ReviewMetrics.WRITE_DROPPED).functionCounter().count()).isEqualTo(1);
    }

    @Test
    @DisplayName("주 공급자가 다 답하지 못해 관측하지 않고 넘긴 섹션 수가 나온다")
    void countsSectionsLeftUnobserved() {
        scenario.observe(answers().build());
        scenario.observe(Exchanges.of(FORM).answered("company", COMPANY, 0.91).answered("birth", BIRTH, 0.95).build());

        assertThat(registry.get(ReviewMetrics.SECTIONS_SKIPPED).functionCounter().count()).isEqualTo(2);
    }

    @Test
    @DisplayName("감시가 AI에 다시 물으며 부른 호출 수가 나온다")
    void countsModelCallsMadeByTheWatch() {
        scenario.ripen();
        decide();
        Map<String, FieldMapping> same = Map.of("company", new FieldMapping(DEPARTMENT, 0.9, true, null));

        scenario.observe(scenario.decided().reask(() -> reasked(same)).build());

        assertThat(registry.get(ReviewMetrics.WATCH_CALLS).functionCounter().count()).isEqualTo(WATCH_CALLS);
    }

    private void decide() {
        String revision = scenario.sheets().sheet(SITE).revision();
        scenario.decisions().decide(SITE, new ReviewDecisionRequest(revision, List.of()));
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await(5, TimeUnit.SECONDS);
        }
        catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }
}
