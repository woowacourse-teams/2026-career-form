package com.careerform.quality.service;

import java.time.Clock;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import lombok.RequiredArgsConstructor;

import com.careerform.quality.QualityCollectionService.Run;
import com.careerform.quality.QualityCollectionService.SnapshotLink;
import com.careerform.quality.domain.QualityDigest;
import com.careerform.quality.domain.QualityExecution;
import com.careerform.quality.domain.QualityExecution.Field;
import com.careerform.quality.domain.QualityRecord.Group;
import com.careerform.quality.service.QualityProjection.Snapshot;

/** 분석 스냅샷의 칸과 연결 정보를 실행 기록에 합친다. */
@RequiredArgsConstructor
public final class QualitySnapshotAttacher {

    private final Clock clock;

    public Run attach(Run run, Snapshot snapshot, Group group, String publicLink) {
        if (snapshot == null) {
            return run;
        }
        if (snapshot.fields().size() > 2000 || run.snapshots().size() >= 200) {
            throw new IllegalArgumentException("Quality observation unavailable");
        }
        String prefix = QualityDigest.of(group.toString()) + ":" + snapshot.snapshotKey() + ":";
        SnapshotLink recorded = run.snapshots().get(snapshot.snapshotKey());
        if (recorded != null && recorded.identityVerified()) {
            if (!recorded.group().equals(group)
                || !recorded.aliases().keySet()
                    .equals(snapshot.fields().stream().map(QualityProjection.Field::key).collect(Collectors.toSet()))) {
                throw new IllegalArgumentException("Quality observation unavailable");
            }
            return run;
        }
        Map<String, String> aliases =
            snapshot.fields().stream().collect(Collectors.toUnmodifiableMap(QualityProjection.Field::key,
            field -> prefix + field.position()));
        Map<String, String> controls = snapshot.fields().stream()
            .collect(Collectors.toUnmodifiableMap(field -> prefix + field.position(), QualityProjection.Field::control));
        String safe = QualityPublicLinks.validate(group.host(), publicLink);
        SnapshotLink link =
            new SnapshotLink(group, aliases, controls, false, safe == null ? null : QualityPostings.id(group, safe),
            snapshot.baseline());
        SnapshotLink existing = run.snapshots().get(snapshot.snapshotKey());
        if (existing != null && !existing.equals(link)) {
            throw new IllegalArgumentException("Quality observation unavailable");
        }
        Map<String, Field> snapshotFields =
            snapshot.fields().stream().collect(Collectors.toUnmodifiableMap(field -> prefix + field.position(),
            field -> {
                Field prior = run.execution().fields().get(prefix + field.position());
                return QualityExecution.Field.of(field.mapped() || (prior != null && prior.mapped()),
                    field.eligible() || (prior != null && prior.eligible()), prior == null ? null : prior.progress(),
                    prior != null && prior.observed());
            }));
        Map<String, Field> fields = Stream.concat(
            run.execution().fields().entrySet().stream().filter(entry -> !snapshotFields.containsKey(entry.getKey())),
            snapshotFields.entrySet().stream()).collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));
        if (fields.size() > 2000) {
            throw new IllegalArgumentException("Quality observation unavailable");
        }
        Map<String, SnapshotLink> snapshots = Stream.concat(
            run.snapshots().entrySet().stream().filter(entry -> !entry.getKey().equals(snapshot.snapshotKey())),
            Stream.of(Map.entry(snapshot.snapshotKey(), link)))
            .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));
        return new Run(run.tokenHash(), new QualityExecution(run.execution().startedAt(), clock.instant(), fields,
            run.execution().events(), run.execution().terminal()), snapshots,
            snapshots.values().stream().map(value -> value.group().structure()).distinct().count() > 1);
    }
}
