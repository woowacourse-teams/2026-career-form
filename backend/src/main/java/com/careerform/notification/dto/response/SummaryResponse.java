package com.careerform.notification.dto.response;

import java.time.Instant;

import com.careerform.notification.domain.DeliverySummary;
import com.careerform.notification.service.JobPostingService.Summary;

/** 요약 응답. roleSelectedSubscriptions는 받을 직무를 1개 이상 고른 구독 수다. */
public record SummaryResponse(
    Instant from,
    Instant to,
    long postings,
    Deliveries deliveries,
    Double acceptanceRate,
    Double abandonRate,
    Latency latencyMillis,
    long subscriptions,
    long roleSelectedSubscriptions
) {
    public record Deliveries(long pending, long sending, long accepted, long abandoned, long total, Double averageAttempts) { }

    public record Latency(Long p50, Long p95) { }

    public static SummaryResponse from(Summary summary) {
        DeliverySummary totals = summary.deliveries();
        Deliveries deliveries = new Deliveries(totals.pending(), totals.sending(), totals.accepted(),
            totals.abandoned(), totals.total(), summary.averageAttempts());
        Latency latency = new Latency(totals.latencyP50Millis(), totals.latencyP95Millis());
        return new SummaryResponse(summary.from(), summary.to(), summary.postings(), deliveries,
            summary.acceptanceRate(), summary.abandonRate(), latency,
            summary.subscriptions(), summary.roleSelectedSubscriptions());
    }
}
