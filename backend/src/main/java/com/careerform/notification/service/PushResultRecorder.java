package com.careerform.notification.service;

import java.time.Clock;
import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import lombok.RequiredArgsConstructor;

import com.careerform.notification.domain.PushDelivery;
import com.careerform.notification.domain.PushDelivery.Status;
import com.careerform.notification.repository.NotificationStore;
import com.careerform.notification.service.RetryPolicy.Abandon;
import com.careerform.notification.service.RetryPolicy.Accepted;
import com.careerform.notification.service.RetryPolicy.Decision;
import com.careerform.notification.service.RetryPolicy.Retry;

/** 발송 판정을 발송 문서에 반영하고 건수, 지표, 로그를 남긴다. */
@RequiredArgsConstructor
final class PushResultRecorder {

    /** 로그 수집 설정이 바뀌지 않도록 발송기의 로거 이름을 쓴다. */
    private static final Logger log = LoggerFactory.getLogger(PushDispatcher.class);

    private final NotificationStore store;
    private final Clock clock;
    private final PushDispatchMetrics metrics;

    void apply(PushDelivery claimed, Decision decision, PushCycleCounters counters, long durationMs) {
        switch (decision) {
            case Accepted accepted -> finish(claimed, claimed.accepted(accepted.statusCode()), counters, durationMs);
            case Retry retry -> finish(
                claimed, claimed.retry(retry.nextAttemptAt(), retry.statusCode(), retry.reason()), counters, durationMs);
            case Abandon abandon -> abandon(claimed, abandon, counters, durationMs);
        }
    }

    /** 보내지 않고 포기한다. */
    void giveUp(PushDelivery claimed, String reason, PushCycleCounters counters) {
        finish(claimed, claimed.abandoned(claimed.lastResponseCode(), reason), counters, 0);
    }

    private void abandon(PushDelivery claimed, Abandon abandon, PushCycleCounters counters, long durationMs) {
        if (abandon.removeSubscription()) {
            store.deleteSubscription(claimed.subscriptionId());
        }
        if ("INVALID_REQUEST".equals(abandon.reason())) {
            log.warn("PUSH_INVALID_REQUEST postingId={} deliveryId={} attempt={} responseCode={}", claimed.postingId(),
                claimed.id(), claimed.attempts(), abandon.statusCode());
        }
        finish(claimed, claimed.abandoned(abandon.statusCode(), abandon.reason()), counters, durationMs);
    }

    private void finish(PushDelivery claimed, PushDelivery next, PushCycleCounters counters, long durationMs) {
        if (!store.completeDelivery(claimed, next)) {
            counters.stale.incrementAndGet();
            log.info("PUSH_RESULT_STALE postingId={} deliveryId={} attempt={}", claimed.postingId(), claimed.id(),
                claimed.attempts());
            return;
        }
        String outcome = count(next, counters);
        metrics.delivery(outcome, next.lastReason());
        log.info("PUSH_RESULT postingId={} deliveryId={} attempt={} outcome={} reason={} responseCode={} nextAttemptAt={} durationMs={}",
            next.postingId(), next.id(), next.attempts(), outcome, next.lastReason(), next.lastResponseCode(),
            next.status() == Status.PENDING ? next.nextAttemptAt() : null, durationMs);
    }

    private String count(PushDelivery next, PushCycleCounters counters) {
        return switch (next.status()) {
            case ACCEPTED -> {
                counters.accepted.incrementAndGet();
                metrics.latency(Duration.between(next.scheduledAt(), clock.instant()));
                yield "accepted";
            }
            case PENDING -> {
                counters.retried.incrementAndGet();
                yield "retry";
            }
            case ABANDONED -> {
                counters.abandoned.incrementAndGet();
                yield "abandoned";
            }
            case SENDING -> throw new IllegalStateException("Delivery cannot finish as SENDING");
        };
    }
}
