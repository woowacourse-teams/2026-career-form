package com.careerform.quality.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.careerform.quality.service.QualityObservedStats;

public record QualityStatsResponse(Instant from, Instant to, List<Row> rows, List<Failure> failures) {
    public QualityStatsResponse {
        rows = List.copyOf(rows);
        failures = List.copyOf(failures);
    }

    public record Dimension(
        String environment,
        String site,
        String host,
        String siteIdentity,
        String structure,
        String route,
        String version,
        String dateKst
    ) {
        public static Dimension of(
            String environment,
            String site,
            String host,
            String siteIdentity,
            String structure,
            String route,
            String version,
            String dateKst
        ) {
            return new Dimension(environment, site, host, siteIdentity, structure, route, version, dateKst);
        }
    }

    public record Row(
        Dimension dimension,
        long analysisRequests,
        long executionCount,
        long reportedExecutions,
        Double reportingRate,
        long pending,
        long unobserved,
        long cancelled,
        long deduplicationUnknown,
        long collected,
        long mapped,
        Double mappingRate,
        long uniqueCollected,
        long uniqueMapped,
        long reportedCollected,
        long reportedMapped,
        long bound,
        long attempted,
        long written,
        long retained,
        long inputResultObserved,
        long inputResultUnobserved,
        long retentionObserved,
        long retentionUnobserved,
        Double bindingRate,
        Double inputSuccessRate,
        Double retentionRate,
        Double collectedRetentionRate,
        Double observedInputSuccessRate,
        Double observedRetentionRate,
        long humanDenominator,
        long humanExecutions,
        long unregistered,
        long scopeMismatch,
        Double humanCollectedCoverage,
        Double humanMappedCoverage,
        Double humanWrittenCoverage,
        Double humanRetainedCoverage,
        String humanLabel,
        String observationLabel,
        long aiCalls,
        long aiFailures,
        long aiTimeouts,
        Double aiFailureRate,
        Double aiTimeoutRate,
        Long analysisP95Ms,
        long analysisSamples,
        long analysisOverflow,
        Long aiP95Ms,
        long aiSamples,
        long aiOverflow,
        Map<String, Long> reasons,
        QualityObservedStats observed,
        String time,
        String series,
        String siteLabel,
        HumanSample human
    ) {
        public Row {
            reasons = Map.copyOf(reasons);
        }

        public static Row of(
            Dimension dimension,
            long analysisRequests,
            long executionCount,
            long reportedExecutions,
            Double reportingRate,
            long pending,
            long unobserved,
            long cancelled,
            long deduplicationUnknown,
            long collected,
            long mapped,
            Double mappingRate,
            long uniqueCollected,
            long uniqueMapped,
            long reportedCollected,
            long reportedMapped,
            long bound,
            long attempted,
            long written,
            long retained,
            long inputResultObserved,
            long inputResultUnobserved,
            long retentionObserved,
            long retentionUnobserved,
            Double bindingRate,
            Double inputSuccessRate,
            Double retentionRate,
            Double collectedRetentionRate,
            Double observedInputSuccessRate,
            Double observedRetentionRate,
            long humanDenominator,
            long humanExecutions,
            long unregistered,
            long scopeMismatch,
            Double humanCollectedCoverage,
            Double humanMappedCoverage,
            Double humanWrittenCoverage,
            Double humanRetainedCoverage,
            String humanLabel,
            String observationLabel,
            long aiCalls,
            long aiFailures,
            long aiTimeouts,
            Double aiFailureRate,
            Double aiTimeoutRate,
            Long analysisP95Ms,
            long analysisSamples,
            long analysisOverflow,
            Long aiP95Ms,
            long aiSamples,
            long aiOverflow,
            Map<String, Long> reasons,
            QualityObservedStats observed,
            String time,
            String series,
            String siteLabel,
            HumanSample human
        ) {
            return new Row(
                dimension, analysisRequests, executionCount, reportedExecutions, reportingRate, pending, unobserved,
                cancelled, deduplicationUnknown, collected, mapped, mappingRate, uniqueCollected, uniqueMapped,
                reportedCollected, reportedMapped, bound, attempted, written, retained, inputResultObserved,
                inputResultUnobserved, retentionObserved, retentionUnobserved, bindingRate, inputSuccessRate,
                retentionRate, collectedRetentionRate, observedInputSuccessRate, observedRetentionRate,
                humanDenominator, humanExecutions, unregistered, scopeMismatch, humanCollectedCoverage,
                humanMappedCoverage, humanWrittenCoverage, humanRetainedCoverage, humanLabel, observationLabel, aiCalls,
                aiFailures, aiTimeouts, aiFailureRate, aiTimeoutRate, analysisP95Ms, analysisSamples, analysisOverflow,
                aiP95Ms, aiSamples, aiOverflow, reasons, observed, time, series, siteLabel, human);
        }
    }

    public record SiteOption(String value, String text) {
        public static SiteOption of(String value, String text) {
            return new SiteOption(value, text);
        }
    }

    public record HumanSample(long denominator, long executions, Long collected, Long mapped, Long written,
    Long retained) {
        public static HumanSample of(
            long denominator,
            long executions,
            Long collected,
            Long mapped,
            Long written,
            Long retained
        ) {
            return new HumanSample(denominator, executions, collected, mapped, written, retained);
        }
    }

    public record Failure(Dimension dimension, String cohort, String stage, String reason, String control, long count) {
        public static Failure of(
            Dimension dimension,
            String cohort,
            String stage,
            String reason,
            String control,
            long count
        ) {
            return new Failure(dimension, cohort, stage, reason, control, count);
        }
    }
}
