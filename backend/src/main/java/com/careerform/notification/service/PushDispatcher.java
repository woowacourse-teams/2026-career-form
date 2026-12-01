package com.careerform.notification.service;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.careerform.monitoring.ExternalCallMetrics;
import com.careerform.notification.client.WebPushClient;
import com.careerform.notification.client.WebPushClient.Response;
import com.careerform.notification.config.PushSettings;
import com.careerform.notification.domain.JobPosting;
import com.careerform.notification.domain.PushDelivery;
import com.careerform.notification.domain.PushDelivery.Status;
import com.careerform.notification.domain.PushPayload;
import com.careerform.notification.domain.PushSubscription;
import com.careerform.notification.domain.RetryPolicy;
import com.careerform.notification.domain.RetryPolicy.Abandon;
import com.careerform.notification.domain.RetryPolicy.Accepted;
import com.careerform.notification.domain.RetryPolicy.Decision;
import com.careerform.notification.domain.RetryPolicy.Retry;
import com.careerform.notification.repository.NotificationStore;

/**
 * 한 주기: 먼저 등록이 끊겨 미완료로 남은 마감 전 공고의 빠진 발송 문서를 채운다. 이어서 예정 시각이 지난 대기 건과 리스가 만료된 발송 중 건을 찾아 조건부 갱신으로 선점한 뒤,
 * 구독의 현재 받을 직무를 공고와 재검사하고, 동시성 한도 안에서 Web Push를 보내고 재시도 표에 따라 상태를 바꾼다.
 * 로그에는 발송 ID·공고 ID·응답 코드·소요 시간만 남긴다.
 */
public final class PushDispatcher implements AutoCloseable {
    private static final Logger log = LoggerFactory.getLogger(PushDispatcher.class);
    private final NotificationStore store;
    private final WebPushClient client;
    private final RetryPolicy policy;
    private final PushSettings settings;
    private final Clock clock;
    private final Executor executor;
    private final ExecutorService owned;
    private final PushDispatchMetrics metrics;

    public PushDispatcher(
        NotificationStore store,
        WebPushClient client,
        RetryPolicy policy,
        PushSettings settings,
        Clock clock,
        Executor executor,
        PushDispatchMetrics metrics
    ) {
        this(store, client, policy, settings, clock, executor, null, metrics);
    }

    private PushDispatcher(
        NotificationStore store,
        WebPushClient client,
        RetryPolicy policy,
        PushSettings settings,
        Clock clock,
        Executor executor,
        ExecutorService owned,
        PushDispatchMetrics metrics
    ) {
        this.store = store;
        this.client = client;
        this.policy = policy;
        this.settings = settings;
        this.clock = clock;
        this.executor = executor;
        this.owned = owned;
        this.metrics = metrics;
    }

    /** 가상 스레드 실행기를 직접 소유하는 운영용 발송기. close()가 실행기를 닫는다. */
    public static PushDispatcher withVirtualThreads(
        NotificationStore store,
        WebPushClient client,
        RetryPolicy policy,
        PushSettings settings,
        Clock clock,
        PushDispatchMetrics metrics
    ) {
        ExecutorService executor =
            Executors.newThreadPerTaskExecutor(Thread.ofVirtual().name("push-dispatch-", 0).factory());
        return new PushDispatcher(store, client, policy, settings, clock, executor, executor, metrics);
    }

    public record Cycle(int due, int claimed, int accepted, int retried, int abandoned, int skipped, int stale, Duration duration) { }

    public Cycle dispatch() {
        long started = System.nanoTime();
        Instant now = clock.instant();
        recoverRegistrations(now);
        Counters counters = new Counters();
        HashSet<String> processed = new HashSet<String>();
        ConcurrentHashMap<String, Optional<JobPosting>> postings =
            new ConcurrentHashMap<String, Optional<JobPosting>>();
        Semaphore inFlight = new Semaphore(settings.concurrency());
        ArrayList<CompletableFuture<Void>> futures = new ArrayList<CompletableFuture<Void>>();
        boolean interrupted = false;
        while (!interrupted && processed.size() < settings.maxPerCycle()) {
            List<PushDelivery> due = store.findDueDeliveries(now, settings.batchSize()).stream()
                .filter(delivery -> !processed.contains(delivery.id()))
                .toList();
            if (due.isEmpty()) { break; }
            for (PushDelivery observed : due) {
                processed.add(observed.id());
                counters.due.incrementAndGet();
                Optional<PushDelivery> claimed = store.claimDelivery(observed, now, now.plus(settings.lease()));
                if (claimed.isEmpty()) {
                    counters.skipped.incrementAndGet();
                    continue;
                }
                counters.claimed.incrementAndGet();
                try {
                    inFlight.acquire();
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    interrupted = true;
                    break;
                }
                PushDelivery delivery = claimed.get();
                futures.add(CompletableFuture.runAsync(() -> {
                    try { deliver(delivery, now, postings, counters); }
                    finally { inFlight.release(); }
                }, executor));
            }
        }
        for (CompletableFuture<Void> future : futures) { future.join(); }
        refreshGauges();
        Cycle cycle = counters.cycle(Duration.ofNanos(System.nanoTime() - started));
        metrics.cycle(cycle);
        log.info("PUSH_DISPATCH_CYCLE due={} claimed={} accepted={} retried={} abandoned={} skipped={} stale={} durationMs={}",
            cycle.due(), cycle.claimed(), cycle.accepted(), cycle.retried(), cycle.abandoned(), cycle.skipped(), cycle.stale(),
            cycle.duration().toMillis());
        return cycle;
    }

    /** 미완료 공고 보충. 실패는 로그만 남기고 그 주기의 발송을 막지 않으며, 완료로 바뀌지 않은 공고는 다음 주기에 다시 채운다. */
    private void recoverRegistrations(Instant now) {
        List<JobPosting> incomplete;
        try {
            incomplete = store.findIncompletePostings(now, settings.batchSize());
        } catch (RuntimeException exception) {
            log.warn("POSTING_REGISTRATION_RECOVERY_FAILED failure={}", exception.getClass().getSimpleName());
            return;
        }
        for (JobPosting posting : incomplete) {
            try {
                int targets = PostingDeliveries.refill(store, posting);
                log.info("POSTING_REGISTRATION_RECOVERED postingId={} targets={}", posting.id(), targets);
            } catch (RuntimeException exception) {
                log.warn("POSTING_REGISTRATION_RECOVERY_FAILED postingId={} failure={}", posting.id(),
                    exception.getClass().getSimpleName());
            }
        }
    }

    private void refreshGauges() {
        try {
            metrics.backlog(store.countDeliveries(Status.PENDING), store.countDeliveries(Status.SENDING));
            metrics.subscriptions(store.countSubscriptions());
        } catch (RuntimeException exception) {
            log.warn("PUSH_GAUGE_REFRESH_FAILED failure={}", exception.getClass().getSimpleName());
        }
    }

    @Override
    public void close() {
        if (owned != null) { owned.shutdownNow(); }
    }

    private void deliver(PushDelivery claimed, Instant now, Map<String, Optional<JobPosting>> postings, Counters counters) {
        try {
            Optional<JobPosting> posting = posting(claimed.postingId(), postings);
            if (posting.isEmpty()) {
                finish(claimed, claimed.abandoned(claimed.lastResponseCode(), "POSTING_MISSING"), counters, 0);
                return;
            }
            if (!now.isBefore(posting.get().closesAt())) {
                finish(claimed, claimed.abandoned(claimed.lastResponseCode(), "DEADLINE_PASSED"), counters, 0);
                return;
            }
            Optional<PushSubscription> subscription = store.findSubscription(claimed.subscriptionId());
            if (subscription.isEmpty()) {
                finish(claimed, claimed.abandoned(claimed.lastResponseCode(), "SUBSCRIPTION_MISSING"), counters, 0);
                return;
            }
            if (!receives(posting.get(), subscription.get())) {
                finish(claimed, claimed.abandoned(claimed.lastResponseCode(), "FILTER_MISMATCH"), counters, 0);
                return;
            }
            Duration ttl = Duration.between(now, posting.get().closesAt());
            byte[] payload = PushPayload.of(posting.get(), clock.instant());
            long callStarted = System.nanoTime();
            Decision decision;
            try {
                Response response = client.send(subscription.get(), payload, ttl);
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
            apply(claimed, decision, counters, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - callStarted));
        } catch (RuntimeException exception) {
            Decision decision = policy.onFailure(exception, claimed.attempts(), clock.instant());
            log.warn("PUSH_DELIVERY_FAILED postingId={} deliveryId={} attempt={} failure={}", claimed.postingId(), claimed.id(),
                claimed.attempts(), exception.getClass().getSimpleName());
            apply(claimed, decision, counters, 0);
        }
    }

    /**
     * 공고를 캐시에서 찾고 없으면 저장소에서 읽어 넣는다. computeIfAbsent를 쓰지 않는다. 그 안에서 저장소를 부르면 맵 잠금을 쥔 채 I/O를 하게 되고,
     * 가상 스레드는 그동안 운반 스레드를 놓지 못해 CPU가 적은 컨테이너에서 발송 전체가 멈춘다. 동시에 처음 조회하면 저장소를 여러 번 읽을 수 있지만 결과는 같다.
     */
    private Optional<JobPosting> posting(String id, Map<String, Optional<JobPosting>> postings) {
        Optional<JobPosting> cached = postings.get(id);
        if (cached != null) { return cached; }
        Optional<JobPosting> found = store.findPosting(id);
        Optional<JobPosting> raced = postings.putIfAbsent(id, found);
        return raced != null ? raced : found;
    }

    /** 선점 뒤 재검사. roles가 없는 레거시 공고와 받을 직무를 고르지 않은 구독은 통과하고, 직무를 고른 구독은 공고와 겹쳐야 한다. */
    private boolean receives(JobPosting posting, PushSubscription subscription) {
        if (posting.roles() == null) { return true; }
        List<String> selected = subscription.roles();
        if (selected == null || selected.isEmpty()) { return true; }
        return selected.stream().anyMatch(posting.roles()::contains);
    }

    private void apply(PushDelivery claimed, Decision decision, Counters counters, long durationMs) {
        switch (decision) {
            case Accepted accepted -> finish(claimed, claimed.accepted(accepted.statusCode()), counters, durationMs);
            case Retry retry -> finish(claimed, claimed.retry(retry.nextAttemptAt(), retry.statusCode(),
            retry.reason()),
                counters, durationMs);
            case Abandon abandon -> {
                if (abandon.removeSubscription()) { store.deleteSubscription(claimed.subscriptionId()); }
                if ("INVALID_REQUEST".equals(abandon.reason())) {
                    log.warn("PUSH_INVALID_REQUEST postingId={} deliveryId={} attempt={} responseCode={}", claimed.postingId(),
                        claimed.id(), claimed.attempts(), abandon.statusCode());
                }
                finish(claimed, claimed.abandoned(abandon.statusCode(), abandon.reason()), counters, durationMs);
            }
        }
    }

    private void finish(PushDelivery claimed, PushDelivery next, Counters counters, long durationMs) {
        if (!store.completeDelivery(claimed, next)) {
            counters.stale.incrementAndGet();
            log.info("PUSH_RESULT_STALE postingId={} deliveryId={} attempt={}", claimed.postingId(), claimed.id(), claimed.attempts());
            return;
        }
        String outcome = switch (next.status()) {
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
        metrics.delivery(outcome, next.lastReason());
        log.info("PUSH_RESULT postingId={} deliveryId={} attempt={} outcome={} reason={} responseCode={} nextAttemptAt={} durationMs={}",
            next.postingId(), next.id(), next.attempts(), outcome, next.lastReason(), next.lastResponseCode(),
            next.status() == Status.PENDING ? next.nextAttemptAt() : null, durationMs);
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

    private static final class Counters {
        private final AtomicInteger due = new AtomicInteger();
        private final AtomicInteger claimed = new AtomicInteger();
        private final AtomicInteger accepted = new AtomicInteger();
        private final AtomicInteger retried = new AtomicInteger();
        private final AtomicInteger abandoned = new AtomicInteger();
        private final AtomicInteger skipped = new AtomicInteger();
        private final AtomicInteger stale = new AtomicInteger();

        private Cycle cycle(Duration duration) {
            return new Cycle(due.get(), claimed.get(), accepted.get(), retried.get(), abandoned.get(), skipped.get(), stale.get(),
                duration);
        }
    }

    public static List<String> reasons() {
        return List.of("ACCEPTED", "RETRY_AFTER", "SERVER_ERROR", "TIMEOUT", "IO_ERROR", "UNEXPECTED_STATUS", "INTERNAL_ERROR", "GONE",
            "INVALID_REQUEST", "MAX_ATTEMPTS", "DEADLINE_PASSED", "SUBSCRIPTION_MISSING", "POSTING_MISSING", "FILTER_MISMATCH");
    }
}
