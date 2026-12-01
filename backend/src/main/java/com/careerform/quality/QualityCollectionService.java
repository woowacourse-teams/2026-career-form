package com.careerform.quality;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.slf4j.LoggerFactory;

import com.careerform.quality.domain.QualityDigest;
import com.careerform.quality.service.QualityCorrespondence;
import com.careerform.quality.domain.QualityExecution;
import com.careerform.quality.domain.QualityExecution.ClientState;
import com.careerform.quality.domain.QualityExecution.Field;
import com.careerform.quality.domain.QualityMetrics.Counts;
import com.careerform.quality.service.QualityProjection;
import com.careerform.quality.service.QualityProjection.Baseline;
import com.careerform.quality.service.QualityProjection.Snapshot;
import com.careerform.quality.domain.QualityRecord;
import com.careerform.quality.domain.QualityRecord.Group;
import com.careerform.quality.domain.QualityRecord.Kind;
import com.careerform.quality.service.QualityScope;
import com.careerform.quality.domain.QualitySite;
import com.careerform.quality.repository.QualityDirtySources;
import com.careerform.quality.repository.QualityStore;
import com.careerform.quality.service.QualityPostings;
import com.careerform.quality.service.QualityPublicLinks;
import com.careerform.quality.domain.QualityRetention;
import com.careerform.quality.service.QualityRollup;

public final class QualityCollectionService {
    private final QualityStore store;
    private final Clock clock;
    private final String environment;
    private final String buildVersion;
    private final QualityRollup rollup;
    private final QualityRegistry registry;
    private final SecureRandom random = new SecureRandom();
    private final QualityDirtySources dirty;

    public QualityCollectionService(QualityStore store, Clock clock, String environment, String buildVersion) {
        this(store, clock, environment, buildVersion, null, null);
    }

    public QualityCollectionService(
        QualityStore store,
        Clock clock,
        String environment,
        String buildVersion,
        QualityRollup rollup,
        QualityRegistry registry
    ) {
        this(store, clock, environment, buildVersion, rollup, registry, null);
    }

    public QualityCollectionService(
        QualityStore store,
        Clock clock,
        String environment,
        String buildVersion,
        QualityRollup rollup,
        QualityRegistry registry,
        QualityDirtySources dirty
    ) {
        this.store = store;
        this.clock = clock;
        this.environment = environment;
        this.buildVersion = buildVersion;
        this.rollup = rollup;
        this.registry = registry;
        this.dirty = dirty;
    }

    public record AiCall(String provider, String operation, String outcome, long durationMs, String modelVersion) {
        public AiCall(String provider, String operation, String outcome, long durationMs) {
            this(provider, operation, outcome, durationMs, "UNKNOWN");
        }

        public static AiCall of(
            String provider,
            String operation,
            String outcome,
            long durationMs,
            String modelVersion
        ) {
            return new AiCall(provider, operation, outcome, durationMs, modelVersion);
        }
    }

    public record RequestEvent(
        String operation,
        int status,
        long durationMs,
        Counts counts,
        List<AiCall> calls,
        String routeState,
        String requestId,
        String resultState,
        Map<String, Long> reasons,
        String runId,
        String snapshotKey,
        String linkage
    ) {
        public RequestEvent(
            String operation,
            int status,
            long durationMs,
            Counts counts,
            List<AiCall> calls,
            String routeState,
            String requestId,
            String resultState,
            Map<String, Long> reasons
        ) {
            this(operation, status, durationMs, counts, calls, routeState, requestId, resultState, reasons, null, null, "UNKNOWN");
        }
        public RequestEvent(String operation, int status, long durationMs, Counts counts, List<AiCall> calls) {
            this(operation, status, durationMs, counts, calls, "UNKNOWN", null, "UNKNOWN", Map.of());
        }
        public RequestEvent(
            String operation,
            int status,
            long durationMs,
            Counts counts,
            List<AiCall> calls,
            String routeState,
            String requestId
        ) {
            this(operation, status, durationMs, counts, calls, routeState, requestId, "UNKNOWN", Map.of());
        }
        public RequestEvent {
            calls = List.copyOf(calls);
            reasons = Map.copyOf(reasons);
        }
        RequestEvent linked(String run, Snapshot snapshot, String state) {
            return new RequestEvent(operation, status, durationMs, counts, calls, routeState, requestId, resultState, reasons,
                run, snapshot == null ? null : snapshot.snapshotKey(), state);
        }

        public static RequestEvent of(
            String operation,
            int status,
            long durationMs,
            Counts counts,
            List<AiCall> calls
        ) {
            return new RequestEvent(operation, status, durationMs, counts, calls);
        }

        public static RequestEvent of(
            String operation,
            int status,
            long durationMs,
            Counts counts,
            List<AiCall> calls,
            String routeState,
            String requestId,
            String resultState,
            Map<String, Long> reasons
        ) {
            return new RequestEvent(
                operation, status, durationMs, counts, calls, routeState, requestId, resultState, reasons);
        }
    }

    public record Receipt(String runId, String token) {
        @Override
        public String toString() { return "Receipt[redacted]"; }
    }

    public record SnapshotLink(
        Group group,
        Map<String, String> aliases,
        Map<String, String> controls,
        boolean identityVerified,
        String postingId,
        Baseline baseline
    ) {
        public SnapshotLink(Group group, Map<String, String> aliases, Map<String, String> controls) {
            this(group, aliases, controls, false, null, null);
        }
        public SnapshotLink(
            Group group,
            Map<String, String> aliases,
            Map<String, String> controls,
            boolean identityVerified
        ) {
            this(group, aliases, controls, identityVerified, null, null);
        }
        public SnapshotLink {
            aliases = Map.copyOf(aliases);
            controls = Map.copyOf(controls);
        }

        public static SnapshotLink of(
            Group group,
            Map<String, String> aliases,
            Map<String, String> controls,
            boolean identityVerified,
            String postingId,
            Baseline baseline
        ) {
            return new SnapshotLink(group, aliases, controls, identityVerified, postingId, baseline);
        }
    }

    public record Run(String tokenHash, QualityExecution execution, Map<String, SnapshotLink> snapshots, boolean scopeMismatch) {
        public Run {
            snapshots = Map.copyOf(snapshots);
        }

        public static Run of(
            String tokenHash,
            QualityExecution execution,
            Map<String, SnapshotLink> snapshots,
            boolean scopeMismatch
        ) {
            return new Run(tokenHash, execution, snapshots, scopeMismatch);
        }
    }

    public record Report(
        String eventId,
        String snapshotId,
        Map<String, ClientState> fields,
        QualityExecution.Status finished,
        Map<String, String> identities
    ) {
        public Report(
            String eventId,
            String snapshotId,
            Map<String, ClientState> fields,
            QualityExecution.Status finished
        ) {
            this(eventId, snapshotId, fields, finished, Map.of());
        }
        public Report {
            fields = Map.copyOf(fields);
            identities = identities == null ? Map.of() : Map.copyOf(identities);
        }

        public static Report of(
            String eventId,
            String snapshotId,
            Map<String, ClientState> fields,
            QualityExecution.Status finished,
            Map<String, String> identities
        ) {
            return new Report(eventId, snapshotId, fields, finished, identities);
        }
    }

    public Group group(String site, String structure, String route, Long policyVersion, String extensionVersion) {
        String extension = extensionVersion != null && extensionVersion.matches("[0-9]{1,5}(?:\\.[0-9]{1,5}){0,3}")
            ? extensionVersion
            : "UNKNOWN";
        return Group.of(environment, site, structure, route,
            buildVersion + ":policy=" + (policyVersion == null ? "none" : policyVersion) + ":extension=" + extension);
    }

    public Group group(QualitySite site, String structure, String route, Long policyVersion, String extensionVersion) {
        return group(site, structure, route, policyVersion, extensionVersion,
            QualityScope.current().map(QualityScope::calls).orElse(List.of()));
    }

    public Group group(
        QualitySite site,
        String structure,
        String route,
        Long policyVersion,
        String extensionVersion,
        List<AiCall> calls
    ) {
        Group base = group(site.siteId(), structure, route, policyVersion, extensionVersion);
        String versions =
            calls.stream().map(call -> call.provider() + "." + call.operation() + "=" + call.modelVersion())
            .distinct().sorted().collect(Collectors.joining(","));
        String models = versions.isEmpty() ? "NOT_CALLED" : versions;
        return Group.of(base.environment(), base.site(), base.structure(), base.route(),
            "quality-v1:collector-v1:" + base.version() + ":models=" + models, site.host(), site.status());
    }

    public Receipt observe(
        Group group,
        RequestEvent event,
        Snapshot snapshot,
        String runId,
        String token,
        boolean reportingCapable
    ) {
        return observe(group, event, snapshot, runId, token, reportingCapable, null);
    }

    public Receipt observe(
        Group group,
        RequestEvent event,
        Snapshot snapshot,
        String runId,
        String token,
        boolean reportingCapable,
        String publicLink
    ) {
        try {
            return observeLinked(group, event, snapshot, runId, token, reportingCapable, publicLink);
        } catch (IllegalArgumentException exception) {
            Instant now = clock.instant();
            insert(new QualityRecord("request_" + UUID.randomUUID(), Kind.REQUEST, group, 0, now,
                now.plusSeconds(30L * 86400), event.linked(null, snapshot, "REJECTED")));
            throw exception;
        }
    }

    private Receipt observeLinked(
        Group group,
        RequestEvent event,
        Snapshot snapshot,
        String runId,
        String token,
        boolean reportingCapable,
        String publicLink
    ) {
        return observeLinked(group, event, snapshot, runId, token, reportingCapable, publicLink, false);
    }

    public void register(String runId, String tokenHash, Instant createdAt) {
        Run run = new Run(tokenHash, QualityExecution.start(createdAt, Map.of()), Map.of(), false);
        if (!insert(new QualityRecord(runId, Kind.EXECUTION, group("UNKNOWN", "UNKNOWN", "UNKNOWN", null, null),
            0, createdAt, createdAt.plusSeconds(30L * 86400), run))) { throw unavailable(); }
    }

    public void observeRegistered(
        Group group,
        RequestEvent event,
        Snapshot snapshot,
        String runId,
        String tokenHash,
        String publicLink
    ) {
        observeLinked(group, event, snapshot, runId, tokenHash, true, publicLink, true);
    }

    private Receipt observeLinked(
        Group group,
        RequestEvent event,
        Snapshot snapshot,
        String runId,
        String token,
        boolean reportingCapable,
        String publicLink,
        boolean hashed
    ) {
        Instant now = clock.instant();
        if (reportingCapable && runId != null) {
            QualityRecord previous = owned(runId, token, hashed);
            boolean initializing =
                hashed && previous.group().host().equals("UNKNOWN") && ((Run) previous.payload()).snapshots().isEmpty();
            if (!initializing && !previous.group().host().equals(group.host())) { throw unavailable(); }
            if (!initializing && group.identity() == QualitySite.Status.UNVERIFIED
                && previous.group().identity() == QualitySite.Status.UNVERIFIED) {
                group = group.withSite(previous.group().site());
            } else if (!initializing && !previous.group().site().equals(group.site()) && !((Run) previous.payload()).snapshots().isEmpty()
                && !((Run) previous.payload()).snapshots().values().stream().map(link -> link.group().site()).toList()
                    .contains(group.site())) {
                throw unavailable();
            }
        }
        if (registry != null && snapshot != null && QualityPublicLinks.validate(group.host(), publicLink) != null) {
            registry.observe(group, now, publicLink);
        }
        if (!reportingCapable) {
            insert(new QualityRecord("request_" + UUID.randomUUID(), Kind.REQUEST, group, 0, now,
                now.plusSeconds(30L * 86400), event.linked(null, snapshot, "LEGACY")));
            return null;
        }
        if (runId == null && token == null) {
            byte[] bytes = new byte[32];
            random.nextBytes(bytes);
            Receipt receipt =
                new Receipt(UUID.randomUUID().toString().replace("-", ""), HexFormat.of().formatHex(bytes));
            Run run =
                attach(new Run(QualityDigest.of(receipt.token()), QualityExecution.start(now, Map.of()), Map.of(), false),
                snapshot, group, publicLink);
            if (!insert(new QualityRecord(receipt.runId(), Kind.EXECUTION, group, 0, now,
                now.plusSeconds(30L * 86400), run))) {
                throw unavailable();
            }
            insert(new QualityRecord("request_" + UUID.randomUUID(), Kind.REQUEST, group, 0, now,
                now.plusSeconds(30L * 86400), event.linked(receipt.runId(), snapshot, "VALIDATED")));
            return receipt;
        }
        for (int attempt = 0; attempt < 5; attempt++) {
            QualityRecord previous = owned(runId, token, hashed);
            boolean initializing =
                hashed && previous.group().host().equals("UNKNOWN") && ((Run) previous.payload()).snapshots().isEmpty();
            if (!initializing && !previous.group().host().equals(group.host())) {
                throw unavailable();
            }
            Run next = attach((Run) previous.payload(), snapshot, group, publicLink);
            QualityRecord changed =
                initializing ? new QualityRecord(previous.id(), previous.kind(), group, previous.revision() + 1,
                previous.createdAt(), previous.expiresAt(), next) : previous.withPayload(next);
            if (store.replace(previous, changed)) {
                maintain(changed);
                insert(new QualityRecord("request_" + UUID.randomUUID(), Kind.REQUEST, group, 0, now,
                    now.plusSeconds(30L * 86400), event.linked(runId, snapshot, "VALIDATED")));
                return hashed ? null : new Receipt(runId, token);
            }
        }
        throw unavailable();
    }

    public void report(String runId, String token, Report report) {
        report(runId, token, report, false);
    }

    public void reportRegistered(String runId, String tokenHash, Report report) { report(runId, tokenHash, report, true); }

    private void report(String runId, String token, Report report, boolean hashed) {
        for (int attempt = 0; attempt < 5; attempt++) {
            QualityRecord previous = owned(runId, token, hashed);
            Run original = (Run) previous.payload();
            if (report.eventId() != null && original.execution().events().contains(QualityDigest.of(report.eventId()))) {
                maintain(previous);
                return;
            }
            Run run = QualityCorrespondence.apply(original, report.snapshotId(), report.identities(), clock.instant());
            SnapshotLink link =
                report.snapshotId() == null ? null : run.snapshots().get(QualityDigest.of(report.snapshotId()));
            if (report.fields().size() > 2000 || (link == null && (report.snapshotId() != null || !report.fields().isEmpty()))) {
                throw unavailable();
            }
            Map<String, ClientState> updates =
                report.fields().entrySet().stream().collect(Collectors.toUnmodifiableMap(entry -> {
                String alias = link.aliases().get(QualityDigest.of(report.snapshotId() + "|" + entry.getKey()));
                if (alias == null) {
                    throw unavailable();
                }
                return alias;
            }, Map.Entry::getValue));
            QualityExecution execution =
                run.execution().report(report.eventId(), updates, report.finished(), clock.instant());
            QualityRecord changed =
                previous.withPayload(new Run(run.tokenHash(), execution, run.snapshots(), run.scopeMismatch()));
            if (execution == run.execution() && run == previous.payload() || store.replace(previous, changed)) {
                maintain(execution == run.execution() ? previous : changed);
                return;
            }
        }
        throw unavailable();
    }

    private QualityRecord owned(String runId, String token, boolean hashed) {
        if (runId == null || !runId.matches("[0-9a-f]{32}") || token == null || !token.matches("[0-9a-f]{64}")) {
            throw unavailable();
        }
        QualityRecord record = store.find(runId, clock.instant()).filter(item -> item.kind() == Kind.EXECUTION)
            .orElseThrow(this::unavailable);
        Run run = (Run) record.payload();
        if (!QualityRetention.reportAllowed(record.createdAt(), clock.instant())
            || !MessageDigest.isEqual(run.tokenHash().getBytes(StandardCharsets.US_ASCII),
                (hashed ? token : QualityDigest.of(token)).getBytes(StandardCharsets.US_ASCII))) {
            throw unavailable();
        }
        return record;
    }

    private Run attach(Run run, Snapshot snapshot, Group group, String publicLink) {
        if (snapshot == null) {
            return run;
        }
        if (snapshot.fields().size() > 2000 || run.snapshots().size() >= 200) {
            throw unavailable();
        }
        String prefix = QualityDigest.of(group.toString()) + ":" + snapshot.snapshotKey() + ":";
        SnapshotLink recorded = run.snapshots().get(snapshot.snapshotKey());
        if (recorded != null && recorded.identityVerified()) {
            if (!recorded.group().equals(group)
                || !recorded.aliases().keySet()
                    .equals(snapshot.fields().stream().map(QualityProjection.Field::key).collect(Collectors.toSet()))) {
                throw unavailable();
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
            throw unavailable();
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
            throw unavailable();
        }
        Map<String, SnapshotLink> snapshots = Stream.concat(
            run.snapshots().entrySet().stream().filter(entry -> !entry.getKey().equals(snapshot.snapshotKey())),
            Stream.of(Map.entry(snapshot.snapshotKey(), link)))
            .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));
        return new Run(run.tokenHash(), new QualityExecution(run.execution().startedAt(), clock.instant(), fields,
            run.execution().events(), run.execution().terminal()), snapshots,
            snapshots.values().stream().map(value -> value.group().structure()).distinct().count() > 1);
    }

    private IllegalArgumentException unavailable() {
        return new IllegalArgumentException("Quality observation unavailable");
    }

    private boolean insert(QualityRecord record) {
        boolean inserted = store.insert(record);
        if (inserted) { maintain(record); }
        return inserted;
    }

    private void maintain(QualityRecord record) {
        try {
            if (registry != null && record.kind() == Kind.REQUEST
                && ((RequestEvent) record.payload()).counts() != null && !record.group().structure().equals("UNKNOWN")) {
                registry.observe(record.group(), record.createdAt());
            }
            if (dirty != null) { dirty.mark(record); }
            else if (rollup != null) { rollup.observe(record); }
        } catch (RuntimeException exception) {
            LoggerFactory.getLogger(QualityCollectionService.class).warn("QUALITY_DERIVED_OBSERVATION_UNAVAILABLE");
        }
    }
}
