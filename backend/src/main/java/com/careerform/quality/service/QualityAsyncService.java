package com.careerform.quality.service;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.function.Function;

import tools.jackson.databind.ObjectMapper;

import com.careerform.quality.QualityCollectionService;
import com.careerform.quality.QualityCollectionService.Report;
import com.careerform.quality.QualityCollectionService.RequestEvent;
import com.careerform.quality.QualityRegistry;
import com.careerform.quality.config.QualityTaskQueue;
import com.careerform.quality.domain.QualityCaptureBudget;
import com.careerform.quality.domain.QualityCapturedSnapshot;
import com.careerform.quality.domain.QualityObservationCapture;
import com.careerform.quality.domain.QualityProjection;
import com.careerform.quality.domain.QualityProjection.Snapshot;
import com.careerform.quality.domain.QualityRecord.Group;
import com.careerform.quality.domain.QualitySite;
import com.careerform.quality.exception.QualityAdmissionException;
import com.careerform.quality.service.QualityRegistration.Context;
import com.careerform.quality.service.QualityRegistration.Credentials;
import com.careerform.quality.config.QualityTaskQueue.Prepared;
import com.careerform.quality.dto.QualityRegistrationRequest;

public final class QualityAsyncService {
    private final QualityRegistration registration;
    private final QualityTaskQueue tasks;
    private final QualityCollectionService collector;
    private final QualityRegistry registry;
    private final Function<QualityCapturedSnapshot, Snapshot> projector;
    private final ObjectMapper mapper = new ObjectMapper();

    public QualityAsyncService(
        QualityRegistration registration,
        QualityTaskQueue tasks,
        QualityCollectionService collector,
        QualityRegistry registry
    ) {
        this(registration, tasks, collector, registry, QualityCapturedSnapshot::project);
    }

    public QualityAsyncService(
        QualityRegistration registration,
        QualityTaskQueue tasks,
        QualityCollectionService collector,
        QualityRegistry registry,
        Function<QualityCapturedSnapshot, Snapshot> projector
    ) {
        this.projector = projector;
        this.registration = registration;
        this.tasks = tasks;
        this.collector = collector;
        this.registry = registry;
    }

    public record Observation(
        String connection,
        String host,
        String company,
        boolean greeting,
        String route,
        Long policyVersion,
        String extension,
        String publicLink,
        RequestEvent event,
        Snapshot snapshot
    ) {
        public static Observation of(
            String connection,
            String host,
            String company,
            boolean greeting,
            String route,
            Long policyVersion,
            String extension,
            String publicLink,
            RequestEvent event,
            Snapshot snapshot
        ) {
            return new Observation(
                connection, host, company, greeting, route, policyVersion, extension, publicLink, event, snapshot);
        }
    }

    public String connection(String run, String key) {
        if (run == null && key == null) { return null; }
        try { return registration.connection(run, key); }
        catch (QualityAdmissionException exception) { return null; }
    }

    public Credentials register(QualityRegistrationRequest input) {
        return registration.register(input, context -> tasks.submit(bytes(context), () -> {
            collector.register(context.runId(), context.tokenHash(), context.createdAt());
            registration.prepared(context.connection(), null);
            return true;
        }));
    }

    public boolean observeCaptured(Function<QualityCaptureBudget, QualityObservationCapture> capture) {
        return tasks.submitCaptured(limit -> {
            QualityCaptureBudget budget = new QualityCaptureBudget(limit);
            QualityObservationCapture captured = capture.apply(budget);
            return Prepared.of(budget.bytes(), new Callable<Boolean>() {
                private Observation observation;
                public Boolean call() {
                    if (observation == null) {
                        observation = captured.project(projector);
                        tasks.requireEventSize(bytes(observation));
                    }
                    return collect(observation);
                }
            });
        });
    }

    private boolean collect(Observation observation) {
        Context context = observation.connection() == null ? null : registration.find(observation.connection());
        if (observation.connection() != null && context == null) { return false; }
        if (context != null && !context.persisted()) { return false; }
        Snapshot snapshot = observation.snapshot();
        String host = observation.host();
        QualitySite identity =
            host.equals("UNKNOWN") ? null : QualitySite.identify(host, observation.company(), observation.greeting(),
            registry != null && snapshot != null && registry.dedicated(host.toLowerCase(Locale.ROOT), snapshot.structureKey()),
            context == null ? UUID.randomUUID().toString() : context.runId());
        Group group = identity == null ? collector.group("UNKNOWN", "UNKNOWN", "UNKNOWN", null, null)
            : collector.group(identity, snapshot == null ? "UNKNOWN" : snapshot.structureKey(), observation.route(),
                observation.policyVersion(), observation.extension(), observation.event().calls());
        if (context == null) {
            collector.observe(group, observation.event(), snapshot, null, null, false, observation.publicLink());
        } else {
            collector.observeRegistered(group, observation.event(), snapshot, context.runId(), context.tokenHash(),
                observation.publicLink());
            registration.prepared(context.connection(), snapshot == null ? null : snapshot.snapshotKey());
        }
        return true;
    }

    public void report(String runId, String token, Report report) {
        reportBatch(runId, token, List.of(report));
    }

    public void reportBatch(String runId, String token, List<Report> reports) {
        QualityReports.validateBatch(reports);
        int eventBytes = reports.size() == 1 ? bytes(reports.getFirst()) : bytes(Map.of("reports", reports));
        long retained = QualityReports.retainedBytes(reports);
        registration.reportBatch(runId, token, reports.stream().map(Report::eventId).toList(), context -> {
            List<Report> pending = reports.stream()
                .filter(report -> !context.events().contains(QualityProjection.digest(report.eventId()))).toList();
            String connection = context.connection();
            return tasks.submit(retained, eventBytes, new Callable<Boolean>() {
                private List<PendingReport> remaining;
                public Boolean call() {
                    Context current = registration.find(connection);
                    if (current == null) { throw new QualityAdmissionException(401); }
                    if (!current.persisted()) { return false; }
                    if (remaining == null) {
                        remaining = pending.stream().map(report -> new PendingReport(report,
                            report.snapshotId() == null ? null : QualityProjection.digest(report.snapshotId()))).toList();
                    }
                    PendingReport ready = remaining.stream()
                        .filter(member -> member.snapshotKey() == null || current.snapshots().contains(member.snapshotKey()))
                        .findFirst().orElse(null);
                    if (ready == null) { return false; }
                    collector.reportRegistered(current.runId(), current.tokenHash(), ready.report());
                    remaining = remaining.stream().filter(member -> member != ready).toList();
                    return remaining.isEmpty();
                }
            });
        });
    }

    private record PendingReport(Report report, String snapshotKey) { }

    private int bytes(Object event) { return mapper.writeValueAsBytes(event).length; }
}
