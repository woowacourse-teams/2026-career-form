package com.careerform.quality.service.review;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.common.domain.SectionCategories;
import com.careerform.formanalysis.generic.field.application.port.Exchange;
import com.careerform.formanalysis.generic.field.application.port.FieldObservations;
import com.careerform.formanalysis.generic.field.domain.signature.SiteKey;
import com.careerform.quality.domain.review.Sighting;
import com.careerform.quality.domain.review.SiteObservation;
import com.careerform.quality.repository.review.ReviewStore;
import com.careerform.quality.repository.review.ReviewStore.Durability;

/**
 * 칸 매칭이 끝난 요청을 사이트 관측과 일별 집계에 쌓는다. 요청 스레드에서는 대기열에 넣기만 하고,
 * 읽고 쓰는 일은 기록 스레드가 응답 뒤에 한다.
 */
@RequiredArgsConstructor
public final class ObservationRecorder implements FieldObservations {

    private static final Logger log = LoggerFactory.getLogger(ObservationRecorder.class);
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final int WRITE_ATTEMPTS = 5;

    private final ReviewStore store;
    private final RecorderQueue queue;
    private final Clock clock;
    private final PolicyWatch watch;
    private final ExecutionLedger ledger;
    private final SectionCategories categories;
    private final AtomicLong droppedWrites = new AtomicLong();
    private final AtomicLong skippedSections = new AtomicLong();

    @Override
    public void handOff(Exchange exchange) {
        if (!exchange.lookup().recordable()) {
            return;
        }
        // 실행 결과 보고가 대응표보다 먼저 오지 않도록, 대응표는 기록 스레드를 기다리지 않고 바로 적는다.
        ledger.answered(exchange);
        queue.offer(() -> record(exchange));
    }

    /** 다른 쓰기와 다섯 번 어긋나 버린 기록 수. */
    public long droppedWrites() {
        return droppedWrites.get();
    }

    /** 주 공급자가 다 답하지 못해 관측하지 않고 넘긴 섹션 수. */
    public long skippedSections() {
        return skippedSections.get();
    }

    void record(Exchange exchange) {
        String today = LocalDate.now(clock.withZone(SEOUL)).toString();
        skippedSections.addAndGet(ObservationFold.skippedSections(exchange));
        observe(exchange.lookup().site(), today, ObservationFold.sightings(exchange, categories));
        store.addDaily(today, exchange.fields().size(), exchange.lookup().decidedCandidateIds().size());
        // 감시는 기록을 마친 뒤에 돈다. 감시가 다시 물어 받은 답은 관측에 쌓지 않는다.
        watch.watch(exchange);
    }

    private void observe(SiteKey site, String today, List<Sighting> sightings) {
        for (int attempt = 0; attempt < WRITE_ATTEMPTS; attempt++) {
            if (written(site, today, sightings)) {
                return;
            }
        }
        droppedWrites.incrementAndGet();
        log.warn("REVIEW_OBSERVATION_DROPPED attempts={}", WRITE_ATTEMPTS);
    }

    /** 읽은 문서 버전이 그대로일 때만 쓴다. 그사이 다른 쓰기가 있었으면 false를 돌려 다시 읽게 한다. */
    private boolean written(SiteKey site, String today, List<Sighting> sightings) {
        Optional<SiteObservation> active = store.activeObservation(site.siteId());
        if (active.isPresent()) {
            return store.replace(active.get(), active.get().observed(today, sightings), Durability.ACKNOWLEDGED);
        }
        long generation = store.latestGeneration(site.siteId()) + 1;
        return store.insert(SiteObservation.start(site.siteId(), site.host(), generation).observed(today, sightings));
    }
}
