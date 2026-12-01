package com.careerform.notification.service;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import lombok.RequiredArgsConstructor;

import com.careerform.monitoring.ExternalCallMetrics;
import com.careerform.notification.client.WebPushClient;
import com.careerform.notification.client.WebPushClient.Response;
import com.careerform.notification.domain.JobPosting;
import com.careerform.notification.domain.PushDelivery;
import com.careerform.notification.domain.PushPayload;
import com.careerform.notification.domain.PushSubscription;
import com.careerform.notification.repository.NotificationStore;
import com.careerform.notification.service.RetryPolicy.Abandon;
import com.careerform.notification.service.RetryPolicy.Accepted;
import com.careerform.notification.service.RetryPolicy.Decision;
import com.careerform.notification.service.RetryPolicy.Retry;

/** 선점한 발송 한 건을 다시 확인하고 Web Push를 보낸다. */
@RequiredArgsConstructor
final class PushDeliveryProcessor {

    /** 로그 수집 설정이 바뀌지 않도록 발송기의 로거 이름을 쓴다. */
    private static final Logger log = LoggerFactory.getLogger(PushDispatcher.class);

    private final NotificationStore store;
    private final WebPushClient client;
    private final RetryPolicy policy;
    private final Clock clock;
    private final PushDispatchMetrics metrics;
    private final PushResultRecorder recorder;

    void deliver(
        PushDelivery claimed,
        Instant now,
        Map<String, Optional<JobPosting>> postings,
        PushCycleCounters counters
    ) {
        try {
            Optional<JobPosting> posting = posting(claimed.postingId(), postings);
            if (posting.isEmpty()) {
                recorder.giveUp(claimed, "POSTING_MISSING", counters);
                return;
            }
            if (!now.isBefore(posting.get().closesAt())) {
                recorder.giveUp(claimed, "DEADLINE_PASSED", counters);
                return;
            }
            Optional<PushSubscription> subscription = store.findSubscription(claimed.subscriptionId());
            if (subscription.isEmpty()) {
                recorder.giveUp(claimed, "SUBSCRIPTION_MISSING", counters);
                return;
            }
            if (!posting.get().deliversTo(subscription.get())) {
                recorder.giveUp(claimed, "FILTER_MISMATCH", counters);
                return;
            }
            send(claimed, posting.get(), subscription.get(), now, counters);
        } catch (RuntimeException exception) {
            Decision decision = policy.onFailure(exception, claimed.attempts(), clock.instant());
            log.warn("PUSH_DELIVERY_FAILED postingId={} deliveryId={} attempt={} failure={}", claimed.postingId(),
                claimed.id(), claimed.attempts(), exception.getClass().getSimpleName());
            recorder.apply(claimed, decision, counters, 0);
        }
    }

    private void send(
        PushDelivery claimed,
        JobPosting posting,
        PushSubscription subscription,
        Instant now,
        PushCycleCounters counters
    ) {
        Duration ttl = Duration.between(now, posting.closesAt());
        byte[] payload = PushPayload.of(posting, clock.instant());
        long callStarted = System.nanoTime();
        Decision decision;
        try {
            Response response = client.send(subscription, payload, ttl);
            decision = policy.onResponse(response, claimed.attempts(), clock.instant());
            metrics.send(sendOutcome(decision), System.nanoTime() - callStarted, response.statusCode() >= 400, false);
        } catch (IOException exception) {
            boolean timeout = ExternalCallMetrics.isTimeout(exception);
            decision = policy.onFailure(exception, claimed.attempts(), clock.instant());
            metrics.send(timeout ? "timeout" : "error", System.nanoTime() - callStarted, true, timeout);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            log.warn("PUSH_SEND_INTERRUPTED postingId={} deliveryId={} attempt={}", claimed.postingId(), claimed.id(),
                claimed.attempts());
            return;
        }
        recorder.apply(claimed, decision, counters, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - callStarted));
    }

    /**
     * 공고를 캐시에서 찾고 없으면 저장소에서 읽어 넣는다. computeIfAbsent를 쓰지 않는다. 그 안에서 저장소를 부르면 맵 잠금을 쥔 채 I/O를 하게 되고,
     * 가상 스레드는 그동안 운반 스레드를 놓지 못해 CPU가 적은 컨테이너에서 발송 전체가 멈춘다. 동시에 처음 조회하면 저장소를 여러 번 읽을 수 있지만 결과는 같다.
     */
    private Optional<JobPosting> posting(String id, Map<String, Optional<JobPosting>> postings) {
        Optional<JobPosting> cached = postings.get(id);
        if (cached != null) {
            return cached;
        }
        Optional<JobPosting> found = store.findPosting(id);
        Optional<JobPosting> raced = postings.putIfAbsent(id, found);
        return raced != null ? raced : found;
    }

    private static String sendOutcome(Decision decision) {
        return switch (decision) {
            case Accepted accepted -> "accepted";
            case Retry retry -> "RETRY_AFTER".equals(retry.reason()) ? "retry_after" : "failure";
            case Abandon abandon -> switch (abandon.reason()) {
                case "GONE" -> "gone";
                case "INVALID_REQUEST" -> "invalid";
                default -> "failure";
            };
        };
    }
}
