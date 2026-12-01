package com.careerform.quality.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import lombok.RequiredArgsConstructor;

import com.careerform.quality.QualityCollectionService.RequestEvent;
import com.careerform.quality.QualityCollectionService.Run;
import com.careerform.quality.QualityCollectionService.SnapshotLink;
import com.careerform.quality.QualityDailyAggregate;
import com.careerform.quality.QualityDailyAggregate.Contribution;
import com.careerform.quality.QualityRegistry;
import com.careerform.quality.QualityRegistry.Reference;
import com.careerform.quality.domain.QualityExecution;
import com.careerform.quality.domain.QualityExecution.Field;
import com.careerform.quality.domain.QualityExecution.Reason;
import com.careerform.quality.domain.QualityHistogram;
import com.careerform.quality.domain.QualityMetrics.Counts;
import com.careerform.quality.domain.QualityProjection;
import com.careerform.quality.domain.QualityRecord;
import com.careerform.quality.domain.QualityRecord.Group;
import com.careerform.quality.domain.QualityRecord.Kind;
import com.careerform.quality.domain.QualitySite;
import com.careerform.quality.repository.QualityStore;

@RequiredArgsConstructor
public final class QualityRollup {
    private static final Counts ZERO = Counts.of(0, 0, 0, 0, 0, 0);
    private static final ZoneId ZONE = ZoneId.of("Asia/Seoul");
    private final QualityStore store;
    private final QualityRegistry registry;
    private final Clock clock;

    public void observe(QualityRecord record) {
        if (record.kind() == Kind.REQUEST) {
            RequestEvent request = (RequestEvent) record.payload();
            Map<String, Long> reasons =
                !request.routeState().equals("ADAPTER") && !request.routeState().equals("GENERIC")
                && !request.routeState().equals("UNKNOWN")
                ? Map.of("ANALYSIS|" + request.routeState() + "|ALL", 1L) : Map.<String, Long>of();
            Map<String, Long> resultReason =
                request.resultState().equals("COMPLETE") || request.resultState().equals("UNKNOWN")
                ? Map.<String, Long>of() : Map.of("ANALYSIS|" + request.resultState() + "|ALL", 1L);
            Map<String, Long> combined =
                Stream.of(reasons, resultReason, request.reasons()).flatMap(value -> value.entrySet().stream())
                .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue, Math::addExact));
            Contribution contribution = Contribution.of(record.revision(), 1, 0,
                request.counts() == null ? ZERO : request.counts(),
                ZERO, 0, null, null, combined, QualityHistogram.sample(request.durationMs()),
                request.calls().stream().map(call -> QualityHistogram.sample(call.durationMs()))
                    .reduce(QualityHistogram.empty(), QualityHistogram::plus),
                request.calls().size(), request.calls().stream().filter(call -> !call.outcome().equals("success")).count(),
                request.calls().stream().filter(call -> call.outcome().equals("timeout")).count(), null, false);
            save(record, record.group(), contribution);
        } else if (record.kind() == Kind.EXECUTION) {
            Run run = (Run) record.payload();
            Set<Group> groups = Stream.concat(Stream.of(record.group()),
                run.snapshots().values().stream().map(SnapshotLink::group))
                .collect(Collectors.toUnmodifiableSet());
            for (Group group : groups) { save(record, group, execution(record, run, group)); }
        }
    }

    private Contribution execution(
        QualityRecord record,
        Run run,
        Group group
    ) {
        List<SnapshotLink> matching =
            run.snapshots().values().stream().filter(link -> link.group().equals(group)).toList();
        boolean deduplicated = matching.size() <= 1 || matching.stream().allMatch(SnapshotLink::identityVerified);
        Set<String> keys =
            matching.stream().flatMap(link -> link.aliases().values().stream()).collect(Collectors.toUnmodifiableSet());
        Map<String, Field> fields =
            run.execution().fields().entrySet().stream().filter(entry -> keys.contains(entry.getKey()))
            .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));
        QualityExecution sliced =
            new QualityExecution(run.execution().startedAt(), run.execution().lastObservedAt(), fields,
            run.execution().events(), run.execution().terminal());
        Map<String, String> controls = matching.stream().flatMap(link -> link.controls().entrySet().stream())
            .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue, (first, second) -> first));
        Map<String, Long> reasons =
            !deduplicated ? Map.of("OBSERVATION|DEDUPLICATION_UNOBSERVED|ALL", 1L) : fields.entrySet().stream()
            .filter(entry -> entry.getValue().observed() && entry.getValue().progress().reason() != null)
            .collect(Collectors.toUnmodifiableMap(entry -> stage(entry.getValue().progress().reason()) + "|"
                + entry.getValue().progress().reason()
                + "|" + controls.getOrDefault(entry.getKey(), "UNKNOWN"), entry -> 1L, Long::sum));
        Reference reference = registry.executionReference(group, record.createdAt(), matching);
        boolean belongs = !matching.isEmpty() || run.snapshots().isEmpty();
        return Contribution.of(record.revision(), 0, belongs ? 1 : 0, ZERO, deduplicated ? sliced.counts() : ZERO,
            deduplicated ? fields.values().stream().filter(Field::observed).count() : 0,
            run.execution().lastObservedAt().plusSeconds(1800),
            belongs ? run.execution().terminal() == null ? QualityExecution.Status.RUNNING : run.execution().terminal() : null,
            reasons, QualityHistogram.empty(), QualityHistogram.empty(), 0, 0, 0,
            reference.count(),
            deduplicated && !run.scopeMismatch() && reference.compatible() && group.identity() != QualitySite.Status.UNVERIFIED,
            deduplicated ? sliced.reportedCounts() : ZERO);
    }

    private String stage(Reason reason) {
        return switch (reason) {
            case NOT_MAPPED -> "MAPPING";
            case NOT_APPROVED -> "APPROVAL";
            case PROFILE_VALUE_MISSING, EXISTING_VALUE_PROTECTED, UNSUPPORTED_FORMAT -> "BINDING";
            case RETENTION_LOST, RETENTION_UNOBSERVED -> "RETENTION";
            case CANCELLED -> "END";
            default -> "WRITE";
        };
    }

    private void save(QualityRecord source, Group group, Contribution contribution) {
        LocalDate day = source.createdAt().atZone(ZONE).toLocalDate();
        Instant start = day.atStartOfDay(ZONE).toInstant();
        String id = "daily_" + QualityProjection.digest(day + "|" + group);
        String key = source.kind().name() + "_" + QualityProjection.digest(source.id());
        for (int attempt = 0; attempt < 5; attempt++) {
            Optional<QualityRecord> previous = store.find(id, clock.instant());
            if (previous.isEmpty()) {
                QualityDailyAggregate bucket = QualityDailyAggregate.empty().replace(key, contribution);
                if (store.insert(new QualityRecord(id, Kind.AGGREGATE, group, 0, start,
                    day.plusDays(90).atStartOfDay(ZONE).toInstant(), bucket))) { return; }
            } else {
                QualityRecord current = previous.orElseThrow();
                QualityDailyAggregate bucket = ((QualityDailyAggregate) current.payload()).replace(key, contribution);
                if (bucket == current.payload() || store.replace(current, current.withPayload(bucket))) { return; }
            }
        }
        throw new IllegalStateException("Quality aggregate changed");
    }
}
