package com.careerform.quality.service.review;

import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.request;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.section;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.text;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.generic.field.application.port.Exchange;
import com.careerform.formanalysis.generic.field.domain.signature.SiteKey;
import com.careerform.formanalysis.generic.field.domain.sitepolicy.Decision;
import com.careerform.formanalysis.generic.field.domain.sitepolicy.FieldAnswer;
import com.careerform.formanalysis.generic.field.domain.sitepolicy.FieldDecision;
import com.careerform.formanalysis.generic.field.domain.sitepolicy.SiteDecisions;
import com.careerform.quality.domain.review.ReviewDaily;
import com.careerform.quality.domain.review.SiteObservation;
import com.careerform.quality.repository.review.InMemoryReviewStore;
import com.careerform.quality.repository.review.ReviewStore.Durability;

@DisplayName("관측 기록기")
class ObservationRecorderTest {

    private static final String HOST = "careers.example.test";
    private static final String SITE = SiteKey.of(HOST).siteId();
    private static final String COMPANY = "careers.career.companyName";
    /** 한국 시간으로는 2030-01-04 00:30이다. */
    private static final Instant NOW = Instant.parse("2030-01-03T15:30:00Z");
    private static final GenericFieldsRequest REQUEST = request(
        section("career", "경력", "CAREER", text("company", "회사명"), text("role", "직무")));

    private final InMemoryReviewStore store = new InMemoryReviewStore();
    private final RecorderQueue queue = new RecorderQueue(100);
    private final ObservationRecorder recorder = new ObservationRecorder(store, queue,
        Clock.fixed(NOW, ZoneOffset.UTC), PolicyWatches.of(store), ExecutionLedgers.idle(), Exchanges.CATEGORIES);

    @AfterEach
    void stop() {
        queue.close();
    }

    @Test
    @DisplayName("넘겨받은 요청을 응답 뒤에 사이트 관측과 일별 집계에 쌓는다")
    void recordsHandedOffExchange() {
        recorder.handOff(answered(REQUEST));

        await().atMost(Duration.ofSeconds(3)).untilAsserted(() -> {
            SiteObservation observation = store.activeObservation(SITE).orElseThrow();
            assertThat(observation.host()).isEqualTo(HOST);
            assertThat(observation.generation()).isEqualTo(1);
            assertThat(observation.requests()).isEqualTo(1);
            assertThat(observation.fields()).hasSize(2);
            assertThat(store.dailySince("2030-01-01")).containsExactly(ReviewDaily.of("2030-01-04", 2, 0));
        });
    }

    @Test
    @DisplayName("일별 집계에 요청의 칸 수와 그 가운데 정책이 정한 칸 수를 더한다")
    void talliesFieldsDecidedByPolicy() {
        FieldAnswer company = FieldAnswer.of(COMPANY, null, null);
        SiteDecisions decisions = SiteDecisions.of(1, 1, Map.of(Exchanges.SIGNATURES.of(REQUEST).get("company"),
            new FieldDecision(Decision.APPROVED, company, 0.9, company)));

        recorder.record(Exchanges.of(REQUEST).answered("role", "careers.career.position", 0.9).complete("career")
            .decisions(decisions).build());
        recorder.record(answered(REQUEST));

        assertThat(store.dailySince("2030-01-01")).containsExactly(ReviewDaily.of("2030-01-04", 4, 1));
        assertThat(store.activeObservation(SITE).orElseThrow().requests()).isEqualTo(2);
    }

    @Test
    @DisplayName("날짜는 한국 시간으로 자른다")
    void usesSeoulDate() {
        recorder.record(answered(REQUEST));

        assertThat(store.activeObservation(SITE).orElseThrow().lastRequestedOn()).isEqualTo("2030-01-04");
    }

    @Test
    @DisplayName("host가 같으면 공고 주소가 달라도 한 문서에 쌓는다")
    void sameHostSharesOneDocument() {
        recorder.record(answered(request(HOST, "/jobs/1/apply",
            section("career", "경력", "CAREER", text("company", "회사명"), text("role", "직무")))));
        recorder.record(answered(request(HOST, "/jobs/2/apply",
            section("career", "경력", "CAREER", text("company", "회사명"), text("role", "직무")))));

        assertThat(store.allObservations()).singleElement().satisfies(observation -> {
            assertThat(observation.requests()).isEqualTo(2);
            assertThat(observation.fields()).hasSize(2)
                .allSatisfy(field -> assertThat(field.seen()).isEqualTo(2));
        });
    }

    @Test
    @DisplayName("보관한 관측이 있는 사이트는 다음 세대의 문서에 새로 쌓는다")
    void startsNextGenerationAfterArchive() {
        recorder.record(answered(REQUEST));
        SiteObservation first = store.activeObservation(SITE).orElseThrow();
        store.replace(first, first.archived(NOW), Durability.JOURNALED);

        recorder.record(answered(REQUEST));

        SiteObservation second = store.activeObservation(SITE).orElseThrow();
        assertThat(second.generation()).isEqualTo(2);
        assertThat(second.requests()).isEqualTo(1);
        assertThat(store.allObservations()).hasSize(2);
    }

    @Test
    @DisplayName("다른 쓰기와 어긋나면 다시 읽어 쓰고 다섯 번 어긋나면 그 기록을 버린다")
    void retriesConflictsThenDrops() {
        recorder.record(answered(REQUEST));
        store.conflictObservationWrites(4);

        recorder.record(answered(REQUEST));

        assertThat(store.activeObservation(SITE).orElseThrow().requests()).isEqualTo(2);

        store.conflictObservationWrites(5);
        recorder.record(answered(REQUEST));

        assertThat(store.activeObservation(SITE).orElseThrow().requests()).isEqualTo(2);
        assertThat(recorder.droppedWrites()).isEqualTo(1);
        assertThat(store.dailySince("2030-01-01")).containsExactly(ReviewDaily.of("2030-01-04", 6, 0));
    }

    @Test
    @DisplayName("기록하지 않는 요청은 받지 않는다")
    void ignoresUnrecordableExchange() {
        recorder.handOff(Exchanges.of(REQUEST).answered("company", COMPANY, 0.9).complete("career").notRecordable()
            .build());
        recorder.handOff(answered(REQUEST));

        await().atMost(Duration.ofSeconds(3))
            .untilAsserted(() -> assertThat(store.activeObservation(SITE)).isPresent());
        assertThat(store.activeObservation(SITE).orElseThrow().requests()).isEqualTo(1);
    }

    @Test
    @DisplayName("저장이 멈춰 있어도 넘기는 쪽은 기다리지 않는다")
    void handOffDoesNotWaitForTheStore() throws InterruptedException {
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch started = new CountDownLatch(1);
        queue.offer(() -> {
            started.countDown();
            awaitQuietly(release);
        });
        assertThat(started.await(3, TimeUnit.SECONDS)).isTrue();

        long before = System.nanoTime();
        recorder.handOff(answered(REQUEST));
        long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - before);

        assertThat(elapsedMs).isLessThan(500);
        assertThat(store.activeObservation(SITE)).isEmpty();
        release.countDown();
        await().atMost(Duration.ofSeconds(3))
            .untilAsserted(() -> assertThat(store.activeObservation(SITE)).isPresent());
    }

    @Test
    @DisplayName("대기열 100건이 차 있으면 다음 기록은 버린다")
    void dropsWhenQueueIsFull() throws InterruptedException {
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch started = new CountDownLatch(1);
        queue.offer(() -> {
            started.countDown();
            awaitQuietly(release);
        });
        assertThat(started.await(3, TimeUnit.SECONDS)).isTrue();

        for (int index = 0; index < 101; index++) {
            recorder.handOff(answered(REQUEST));
        }

        assertThat(queue.dropped()).isEqualTo(1);
        release.countDown();
        await().atMost(Duration.ofSeconds(5)).untilAsserted(() ->
            assertThat(store.activeObservation(SITE).map(SiteObservation::requests)).contains(100L));
    }

    @Test
    @DisplayName("기록 하나가 실패해도 다음 기록은 이어서 쌓는다")
    void keepsRecordingAfterFailure() throws InterruptedException {
        store.unavailable(true);
        recorder.handOff(answered(REQUEST));
        RecorderQueues.drain(queue);
        store.unavailable(false);

        recorder.handOff(answered(REQUEST));

        await().atMost(Duration.ofSeconds(3)).untilAsserted(() ->
            assertThat(store.activeObservation(SITE).map(SiteObservation::requests)).contains(1L));
    }

    private static Exchange answered(GenericFieldsRequest request) {
        return Exchanges.of(request).answered("company", COMPANY, 0.9).answered("role", "careers.career.position", 0.9)
            .complete("career").build();
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await(10, TimeUnit.SECONDS);
        }
        catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }
}
