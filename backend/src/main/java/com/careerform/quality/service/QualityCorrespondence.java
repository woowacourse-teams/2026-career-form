package com.careerform.quality.service;

import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.careerform.quality.QualityCollectionService.Run;
import com.careerform.quality.QualityCollectionService.SnapshotLink;
import com.careerform.quality.domain.QualityExecution;
import com.careerform.quality.domain.QualityExecution.ClientState;
import com.careerform.quality.domain.QualityExecution.Field;
import com.careerform.quality.domain.QualityExecution.Reason;
import com.careerform.quality.domain.QualityProjection;

public final class QualityCorrespondence {
    private QualityCorrespondence() { }

    public static Run apply(
        Run run,
        String snapshotId,
        Map<String, String> identities,
        Instant now
    ) {
        if (identities.isEmpty()) { return run; }
        if (snapshotId == null || identities.size() > 2000 || identities.values().stream().distinct().count() != identities.size()
            || identities.values().stream()
                .anyMatch(value -> value.length() > 2048 || !value.matches("e[1-9][0-9]{0,7}(?:\\.e[1-9][0-9]{0,7}){0,99}"))) {
            throw new IllegalArgumentException("Invalid local control correspondence");
        }
        String snapshot = QualityProjection.digest(snapshotId);
        SnapshotLink original = run.snapshots().get(snapshot);
        Map<String, String> hashes = identities.entrySet().stream().collect(Collectors.toUnmodifiableMap(
            entry -> QualityProjection.digest(snapshotId + "|" + entry.getKey()), Map.Entry::getValue));
        if (original == null || !original.aliases().keySet().equals(hashes.keySet())) {
            throw new IllegalArgumentException("Invalid correspondence membership");
        }
        Map<String, String> aliases = hashes.entrySet().stream().collect(Collectors.toUnmodifiableMap(Map.Entry::getKey,
            entry -> QualityProjection.digest(original.group().toString()) + ":control:" + QualityProjection.digest(entry.getValue())));
        if (original.identityVerified()) {
            if (!original.aliases().equals(aliases)) { throw new IllegalArgumentException("Control correspondence changed"); }
            return run;
        }
        Map<String, String> controls =
            aliases.entrySet().stream().collect(Collectors.toUnmodifiableMap(Map.Entry::getValue,
            entry -> original.controls().get(original.aliases().get(entry.getKey()))));
        Map<String, Field> translated =
            aliases.entrySet().stream().collect(Collectors.toUnmodifiableMap(Map.Entry::getValue, entry -> {
            Field source = run.execution().fields().get(original.aliases().get(entry.getKey()));
            Field existing = run.execution().fields().get(entry.getValue());
            return existing == null ? source : merge(existing, source);
        }));
        SnapshotLink link = SnapshotLink.of(original.group(), aliases, controls, true, original.postingId(),
            original.baseline());
        Map<String, SnapshotLink> snapshots =
            Stream.concat(run.snapshots().entrySet().stream().filter(entry -> !entry.getKey().equals(snapshot)),
            Stream.of(Map.entry(snapshot, link)))
            .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));
        Set<String> referenced = snapshots.values().stream().flatMap(value -> value.aliases().values().stream())
            .collect(Collectors.toUnmodifiableSet());
        Map<String, Field> fields = Stream.concat(run.execution().fields().entrySet().stream()
            .filter(entry -> referenced.contains(entry.getKey()) && !translated.containsKey(entry.getKey())),
            translated.entrySet().stream()).collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));
        return Run.of(run.tokenHash(),
            new QualityExecution(run.execution().startedAt(), now, fields, run.execution().events(), run.execution().terminal()),
            snapshots, snapshots.values().stream().map(value -> value.group().structure()).distinct().count() > 1);
    }

    private static Field merge(Field first, Field second) {
        if (!second.observed()) {
            return Field.of(first.mapped() || second.mapped(), first.eligible() || second.eligible(), first.progress(),
                first.observed());
        }
        if (!first.observed()) {
            return Field.of(first.mapped() || second.mapped(), first.eligible() || second.eligible(), second.progress(),
                true);
        }
        ClientState a = first.progress();
        ClientState b = second.progress();
        boolean retained = a.retained() || b.retained();
        boolean written = a.written() || b.written();
        boolean attempted = a.attempted() || b.attempted();
        Reason reason = retained ? null : written ? b.written() ? b.reason() : a.reason()
            : attempted ? b.attempted() ? b.reason() : a.reason() : b.reason();
        return Field.of(first.mapped() || second.mapped(), first.eligible() || second.eligible(),
            ClientState.of(a.bound() || b.bound(), attempted, written, retained, reason), true);
    }
}
