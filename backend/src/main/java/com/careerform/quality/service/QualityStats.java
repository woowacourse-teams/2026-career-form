package com.careerform.quality.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToLongFunction;
import java.util.stream.Collectors;

import lombok.RequiredArgsConstructor;

import com.careerform.quality.QualityDailyAggregate;
import com.careerform.quality.QualityDailyAggregate.Contribution;
import com.careerform.quality.domain.QualityExecution.Status;
import com.careerform.quality.domain.QualityHistogram;
import com.careerform.quality.domain.QualityMetrics.Counts;
import com.careerform.quality.domain.QualityMetrics.Coverage;
import com.careerform.quality.domain.QualityMetrics.CoverageStatus;
import com.careerform.quality.domain.QualityMetrics.Ratios;
import com.careerform.quality.domain.QualityRetention;
import com.careerform.quality.service.QualityObservedStats.Sample;
import com.careerform.quality.domain.QualityRecord;
import com.careerform.quality.domain.QualityRecord.Group;
import com.careerform.quality.domain.QualityRecord.Kind;
import com.careerform.quality.dto.response.QualityStatsResponse;
import com.careerform.quality.dto.response.QualityStatsResponse.Dimension;
import com.careerform.quality.dto.response.QualityStatsResponse.Failure;
import com.careerform.quality.dto.response.QualityStatsResponse.HumanSample;
import com.careerform.quality.dto.response.QualityStatsResponse.Row;
import com.careerform.quality.dto.response.QualityStatsResponse.SiteOption;
import com.careerform.quality.repository.QualityStore;
import com.careerform.quality.repository.QualityStore.Query;

@RequiredArgsConstructor
public final class QualityStats {
    private static final ZoneId ZONE = ZoneId.of("Asia/Seoul");
    private static final Counts ZERO = Counts.of(0, 0, 0, 0, 0, 0);
    private final QualityStore store;
    private final Clock clock;
    private final String environment;

    private record Source(String id, Contribution value) {
    }

    public QualityStatsResponse query(
        Instant from,
        Instant to,
        String site,
        String structure,
        String route,
        String version,
        String groupBy
    ) {
        Instant now = clock.instant();
        Instant start =
            from == null ? now.atZone(ZONE).toLocalDate().minusDays(6).atStartOfDay(ZONE).toInstant() : from;
        Instant end = to == null ? now.atZone(ZONE).toLocalDate().plusDays(1).atStartOfDay(ZONE).toInstant() : to;
        QualityRetention.checkRange(start, end, true);
        Instant firstDay = start.atZone(ZONE).toLocalDate().atStartOfDay(ZONE).toInstant();
        Instant boundary = end.atZone(ZONE).toLocalDate().atStartOfDay(ZONE).toInstant();
        Instant lastDay =
            end.equals(boundary) ? end : end.atZone(ZONE).toLocalDate().plusDays(1).atStartOfDay(ZONE).toInstant();
        List<QualityRecord> records = store.list(Query.of(Kind.AGGREGATE, environment,
            clean(site), clean(route), clean(version), firstDay, lastDay, 0, 10001), now);
        if (records.size() > 10000) { throw narrow(); }
        Map<Dimension, List<QualityRecord>> groups =
            records.stream().filter(record -> clean(structure) == null || record.group().structure().equals(structure))
            .filter(record -> ((QualityDailyAggregate) record.payload()).requests() > 0
                || ((QualityDailyAggregate) record.payload()).executions() > 0)
            .collect(Collectors.groupingBy(record -> dimension(record, groupBy)));
        if (groups.size() > 500) { throw narrow(); }
        List<Dimension> dimensions = dimensions(groups, groupBy, firstDay, lastDay);
        List<Row> rows = dimensions.stream()
            .sorted(Comparator.comparing(Dimension::dateKst).thenComparing(Object::toString))
            .map(dimension -> row(dimension, groups.getOrDefault(dimension, List.of()), now)).toList();
        List<Failure> failures = rows.stream().flatMap(row -> row.reasons().entrySet().stream().map(entry -> {
            String[] parts = entry.getKey().split("\\|", 4);
            return Failure.of(row.dimension(), parts[0], parts[1], parts[2], parts[3], entry.getValue());
        })).toList();
        return new QualityStatsResponse(firstDay, lastDay, rows, failures);
    }

    public List<SiteOption> sites(Instant from, Instant to, String structure, String route, String version) {
        return query(from, to, null, structure, route, version, "SITE").rows().stream()
            .map(row -> SiteOption.of(row.dimension().site(), siteName(row.dimension())))
            .sorted(Comparator.comparing(SiteOption::text)).toList();
    }

    private List<Dimension> dimensions(
        Map<Dimension, List<QualityRecord>> groups,
        String groupBy,
        Instant from,
        Instant to
    ) {
        if (!groupBy.equals("VERSION_TREND") && !groupBy.equals("SITE_VERSION_TREND")) { return List.copyOf(groups.keySet()); }
        List<Dimension> templates =
            groups.keySet().stream().map(dimension -> dated(dimension, "ALL")).distinct().toList();
        List<LocalDate> days = from.atZone(ZONE).toLocalDate().datesUntil(to.atZone(ZONE).toLocalDate()).toList();
        if ((long) templates.size() * days.size() > 500) { throw narrow(); }
        return templates.stream().flatMap(dimension -> days.stream().map(day -> dated(dimension, day.toString()))).toList();
    }

    private Dimension dated(Dimension source, String day) {
        return Dimension.of(source.environment(), source.site(), source.host(), source.siteIdentity(),
            source.structure(), source.route(), source.version(), day);
    }

    private String siteName(Dimension dimension) {
        int company = dimension.site().indexOf("|company=");
        return dimension.host() + (company < 0 ? "" : " (" + dimension.site().substring(company + 9) + ")")
            + (dimension.siteIdentity().equals("UNVERIFIED") ? " (사이트 확인 안 됨: "
                + dimension.site().substring(Math.max(0, dimension.site().length() - 8)) + ")" : "");
    }

    private String series(Dimension dimension) {
        String method = switch (dimension.route()) {
            case "STATIC" -> "회사 전용";
            case "GREETING" -> "그리팅 전용";
            case "GENERIC" -> "범용";
            default -> dimension.route();
        };
        return (dimension.site().equals("ALL") ? "" : siteName(dimension) + " / ") + method + " / " + dimension.version();
    }

    private Dimension dimension(QualityRecord record, String groupBy) {
        Group group = record.group();
        return switch (groupBy) {
            case "FULL" -> Dimension.of(environment, group.site(), group.host(), group.identity().name(),
                group.structure(), group.route(), group.version(), "ALL");
            case "ROUTE" -> Dimension.of(environment, "ALL", "ALL", "COMPOSITION_VARIES", "ALL", group.route(),
                "ALL", "ALL");
            case "VERSION_TREND" -> Dimension.of(environment, "ALL", "ALL", "COMPOSITION_VARIES", "ALL",
                group.route(), group.version(), record.createdAt().atZone(ZONE).toLocalDate().toString());
            case "SITE_ROUTE_VERSION" -> Dimension.of(environment, group.site(), group.host(),
                group.identity().name(), "ALL", group.route(), group.version(), "ALL");
            case "SITE_VERSION_TREND" -> Dimension.of(environment, group.site(), group.host(),
                group.identity().name(), "ALL", group.route(), group.version(), record.createdAt().atZone(ZONE).toLocalDate().toString());
            case "SITE" -> Dimension.of(environment, group.site(), group.host(), group.identity().name(), "ALL",
                "ALL", "ALL", "ALL");
            default -> throw new IllegalArgumentException("Invalid grouping");
        };
    }

    private Row row(Dimension dimension, List<QualityRecord> records, Instant now) {
        List<Source> sources =
            records.stream().flatMap(record -> ((QualityDailyAggregate) record.payload()).contributions().entrySet().stream()
            .map(entry -> new Source(entry.getKey(), entry.getValue()))).toList();
        Counts analysis = counts(sources, Contribution::analysisCounts);
        Counts unique = counts(sources, Contribution::executionCounts);
        Counts reported = counts(sources, Contribution::reportedCounts);
        List<Source> references = sources.stream().filter(source -> source.value().executions() > 0
            && source.value().referenceStatus() == CoverageStatus.REFERENCE).toList();
        Counts humanCounts = counts(references, Contribution::executionCounts);
        long denominator = sum(references, value -> value.reference());
        Coverage human = humanCounts.coverage(denominator, true);
        boolean inputCoverageMissing = references.stream().anyMatch(source -> source.value().missingInputCoverage());
        boolean retentionCoverageMissing =
            references.stream().anyMatch(source -> source.value().missingRetentionCoverage());
        Ratios ratios = reported.ratios();
        QualityHistogram analysisTime = sources.stream().map(source -> source.value().analysisTime())
            .reduce(QualityHistogram.empty(), QualityHistogram::plus);
        QualityHistogram aiTime =
            sources.stream().map(source -> source.value().aiTime()).reduce(QualityHistogram.empty(), QualityHistogram::plus);
        long executions = distinct(sources, value -> value.executions() > 0);
        long observed = distinct(sources, value -> value.executions() > 0 && (value.observedFields() > 0
            || value.status() == Status.COMPLETED || value.status() == Status.CANCELLED));
        Map<String, Long> reasons = sources.stream().flatMap(source -> source.value().reasons().entrySet().stream()
            .map(entry -> Map.entry((source.value().requests() > 0 ? "REQUEST|" : "EXECUTION|") + entry.getKey(), entry.getValue())))
            .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue, Math::addExact));
        long calls = sum(sources, Contribution::aiCalls);
        long failures = sum(sources, Contribution::aiFailures);
        long timeouts = sum(sources, Contribution::aiTimeouts);
        long inputObserved = sum(sources, Contribution::inputObserved);
        long retentionObserved = sum(sources, Contribution::retentionObserved);
        long correspondenceMissing = distinct(sources, Contribution::deduplicationUnknown);
        boolean fieldsMissing = sources.stream().anyMatch(source -> source.value().executions() > 0
            && source.value().observedFields() < source.value().executionCounts().discovered());
        return Row.of(dimension, sum(sources, Contribution::requests), executions, observed,
            ratio(observed, executions),
            distinct(sources, value -> value.pending(now)), distinct(sources, value -> value.missing(now)),
            distinct(sources, value -> value.status() == Status.CANCELLED), correspondenceMissing,
            analysis.discovered(),
            analysis.mapped(), analysis.ratios().mapping(),
            unique.discovered(), unique.mapped(), reported.discovered(), reported.mapped(), reported.bound(), reported.attempted(),
            reported.written(), reported.retained(),
            inputObserved, sum(sources, Contribution::inputUnobserved), retentionObserved,
            sum(sources, Contribution::retentionUnobserved),
            correspondenceMissing == 0 && !fieldsMissing ? ratios.binding() : null,
            correspondenceMissing == 0 && !fieldsMissing && reported.attempted() == inputObserved ? ratios.inputSuccess() : null,
            correspondenceMissing == 0 && !fieldsMissing && reported.written() == retentionObserved ? ratios.retention() : null,
            correspondenceMissing == 0 && !fieldsMissing && reported.attempted() == inputObserved && reported.written() == retentionObserved
                ? ratios.collectedRetention()
                : null,
            ratio(reported.written(), inputObserved), ratio(reported.retained(), retentionObserved), denominator,
            distinct(references, value -> true),
            distinct(sources, value -> value.executions() > 0 && value.reference() == null),
            distinct(sources, value -> value.executions() > 0
                && value.referenceStatus() == CoverageStatus.SCOPE_MISMATCH),
            human.discovered(), human.mapped(), inputCoverageMissing ? null : human.written(),
            retentionCoverageMissing ? null : human.retained(),
            "사람 확인 분모, 정확도 미검증", "클라이언트 보고, 입력 후 1초 확인",
            calls, failures, timeouts, ratio(failures, calls), ratio(timeouts, calls), analysisTime.p95(), analysisTime.samples(),
            analysisTime.overflow(),
            aiTime.p95(), aiTime.samples(), aiTime.overflow(), reasons,
            QualityObservedStats.from(sources.stream()
                .map(source -> Sample.of(source.id(), source.value())).toList()),
            dimension.dateKst().equals("ALL")
                ? null
                : LocalDate.parse(dimension.dateKst()).atStartOfDay(ZONE).toInstant().toString(),
            series(dimension), siteName(dimension),
            HumanSample.of(denominator, distinct(references, value -> true),
                human.discovered() == null ? null : humanCounts.discovered(), human.mapped() == null ? null : humanCounts.mapped(),
                inputCoverageMissing || human.written() == null ? null : humanCounts.written(),
                retentionCoverageMissing || human.retained() == null ? null : humanCounts.retained()));
    }

    private Counts counts(List<Source> sources, Function<Contribution, Counts> choose) {
        return sources.stream().map(source -> choose.apply(source.value())).reduce(ZERO, Counts::plus);
    }

    private long sum(List<Source> sources, ToLongFunction<Contribution> choose) {
        return sources.stream().mapToLong(source -> choose.applyAsLong(source.value())).reduce(0, Math::addExact);
    }

    private long distinct(List<Source> sources, Predicate<Contribution> choose) {
        return sources.stream().filter(source -> choose.test(source.value())).map(Source::id).distinct().count();
    }

    private Double ratio(long numerator, long denominator) { return denominator == 0 ? null : (double) numerator / denominator; }

    private String clean(String value) { return value == null || value.isBlank() || value.equals("ALL") ? null : value; }

    private IllegalArgumentException narrow() { return new IllegalArgumentException("Narrow quality filters"); }
}
