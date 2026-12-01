package com.careerform.quality.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import io.micrometer.core.instrument.MeterRegistry;

import com.careerform.quality.domain.QualityProjection;
import com.careerform.quality.dto.QualityRegistrationRequest;
import com.careerform.quality.exception.QualityAdmissionException;

public final class QualityRegistration {
    private final Map<String, Context> connections = new LinkedHashMap<>();
    private final Map<String, Context> runs = new LinkedHashMap<>();
    private final SecureRandom random = new SecureRandom();
    private final int capacity;
    private final Clock clock;
    private final MeterRegistry meters;

    public QualityRegistration(int capacity, Clock clock, MeterRegistry meters) {
        if (capacity < 1) { throw new IllegalArgumentException("Invalid quality registration capacity"); }
        this.capacity = capacity;
        this.clock = clock;
        this.meters = meters;
        meters.gauge("quality.registrations", this, registration -> registration.size());
    }

    public record Credentials(String runId, String token, Instant expiresAt) {
        @Override public String toString() { return "Credentials[redacted]"; }
    }

    public record Context(
        String connection,
        String runId,
        String tokenHash,
        Instant createdAt,
        Set<String> events,
        boolean persisted,
        Set<String> snapshots
    ) {
        public Context {
            events = Set.copyOf(events);
            snapshots = Set.copyOf(snapshots);
        }
        @Override public String toString() { return "Context[redacted]"; }
    }

    public synchronized Credentials register(QualityRegistrationRequest input, Function<Context, Boolean> admit) {
        if (input == null) { reject(400); }
        String connection = connection(input.clientRun(), input.key());
        expire();
        if (connections.containsKey(connection)) { reject(409); }
        if (runs.size() >= capacity) { reject(429); }
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        Instant now = clock.instant();
        Credentials credentials =
            new Credentials(UUID.randomUUID().toString().replace("-", ""), HexFormat.of().formatHex(bytes),
            now.plusSeconds(86400));
        Context context =
            new Context(connection, credentials.runId(), QualityProjection.digest(credentials.token()), now, Set.of(), false,
            Set.of());
        connections.put(connection, context);
        runs.put(context.runId(), context);
        if (!Boolean.TRUE.equals(admit.apply(context))) {
            connections.remove(connection);
            runs.remove(context.runId());
            reject(429);
        }
        return credentials;
    }

    public String connection(String clientRun, String key) {
        if (clientRun == null || !clientRun.matches("[0-9a-f]{32}") || key == null || !key.matches("[0-9a-f]{64}")) { reject(400); }
        return QualityProjection.digest(clientRun + "|" + key);
    }

    public synchronized Context find(String connection) {
        expire();
        return connections.get(connection);
    }

    public synchronized void report(String runId, String token, String eventId, Function<Context, Boolean> admit) {
        reportBatch(runId, token, List.of(eventId), admit);
    }

    public synchronized void reportBatch(String runId, String token, List<String> eventIds, Function<Context, Boolean> admit) {
        expire();
        Context context = runs.get(runId);
        if (context == null || token == null || !token.matches("[0-9a-f]{64}")
            || !MessageDigest.isEqual(context.tokenHash().getBytes(StandardCharsets.US_ASCII),
                QualityProjection.digest(token).getBytes(StandardCharsets.US_ASCII))) {
            reject(401);
        }
        Set<String> events = eventIds.stream().map(QualityProjection::digest).collect(Collectors.toUnmodifiableSet());
        if (context.events().containsAll(events)) { return; }
        Set<String> combined =
            Stream.concat(context.events().stream(), events.stream()).collect(Collectors.toUnmodifiableSet());
        if (combined.size() > 200) { reject(400); }
        if (!Boolean.TRUE.equals(admit.apply(context))) { reject(429); }
        Context next =
            new Context(context.connection(), context.runId(), context.tokenHash(), context.createdAt(), combined,
            context.persisted(), context.snapshots());
        runs.put(runId, next);
        connections.put(next.connection(), next);
    }

    public synchronized void prepared(String connection, String snapshot) {
        expire();
        Context context = connections.get(connection);
        if (context == null) { return; }
        Set<String> snapshots =
            snapshot == null ? context.snapshots() : Stream.concat(context.snapshots().stream(), Stream.of(snapshot))
            .collect(Collectors.toUnmodifiableSet());
        Context next =
            new Context(context.connection(), context.runId(), context.tokenHash(), context.createdAt(), context.events(), true,
            snapshots);
        connections.put(connection, next);
        runs.put(next.runId(), next);
    }

    private synchronized int size() {
        expire();
        return runs.size();
    }

    private void expire() {
        List<Context> expired =
            runs.values().stream().filter(context -> !clock.instant().isBefore(context.createdAt().plusSeconds(86400)))
            .toList();
        for (Context context : expired) {
            runs.remove(context.runId());
            connections.remove(context.connection());
            meters.counter("quality.registration", "outcome", "expired").increment();
        }
    }

    private void reject(int status) {
        meters.counter("quality.registration", "outcome", Integer.toString(status)).increment();
        throw new QualityAdmissionException(status);
    }
}
