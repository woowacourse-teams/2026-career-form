package com.careerform.quality.service;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

import com.careerform.quality.domain.QualityMetrics.Counts;

public final class QualitySelection {

    private static final ZoneId ZONE = ZoneId.of("Asia/Seoul");
    private static final LocalTime NOTIFICATION_TIME = LocalTime.of(9, 20);
    private static final int DAILY_LIMIT = 5;
    private static final int AGING_LIMIT = 2;
    private static final long MIN_SAMPLE = 20;
    private static final Comparator<Candidate> OLDEST = Comparator
        .comparing(Candidate::firstSeen).thenComparing(Candidate::id);

    private QualitySelection() {
    }

    public enum Route {
        STATIC,
        GREETING,
        GENERIC;

        public Route next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    public record Candidate(
        String id,
        Route route,
        Instant firstSeen,
        boolean active,
        boolean claimed,
        Instant deferredUntil,
        long executions,
        Counts counts
    ) {
        public Candidate {
            if (id == null || id.isBlank() || route == null || firstSeen == null
                || counts == null || executions < 0) {
                throw new IllegalArgumentException("확인 후보를 검증할 수 없습니다");
            }
        }

        public boolean pending() {
            return active || claimed;
        }

        public boolean eligibleAt(Instant now) {
            return !firstSeen.isAfter(now)
                && (deferredUntil == null || !deferredUntil.isAfter(now));
        }

        public static Candidate of(
            String id,
            Route route,
            Instant firstSeen,
            boolean active,
            boolean claimed,
            Instant deferredUntil,
            long executions,
            Counts counts
        ) {
            return new Candidate(id, route, firstSeen, active, claimed, deferredUntil, executions, counts);
        }
    }

    public record Batch(List<Candidate> active, List<Candidate> newRequests, Route nextRoute) {
        public Batch {
            active = List.copyOf(active);
            newRequests = List.copyOf(newRequests);
        }
    }

    public static boolean isNotificationTime(Instant now) {
        ZonedDateTime local = now.atZone(ZONE);
        return local.getDayOfWeek() != DayOfWeek.SATURDAY
            && local.getDayOfWeek() != DayOfWeek.SUNDAY
            && !local.toLocalTime().isBefore(NOTIFICATION_TIME);
    }

    public static Batch select(Instant now, List<Candidate> candidates, Route nextRoute) {
        return select(now, candidates, nextRoute, MIN_SAMPLE);
    }

    public static Batch select(Instant now, List<Candidate> candidates, Route nextRoute, long minimumSample) {
        return select(now, candidates, nextRoute, minimumSample, 0);
    }

    public static Batch select(Instant now, List<Candidate> candidates, Route nextRoute, long minimumSample, int existingAssignments) {
        if (existingAssignments < 0) { throw new IllegalArgumentException("Invalid existing assignments"); }
        if (minimumSample < 1) { throw new IllegalArgumentException("Invalid minimum sample"); }
        Objects.requireNonNull(now);
        Objects.requireNonNull(nextRoute);
        List<Candidate> checked = List.copyOf(candidates);
        if (checked.stream().map(Candidate::id).distinct().count() != checked.size()) {
            throw new IllegalArgumentException("확인 후보 식별자가 중복되었습니다");
        }
        if (!isNotificationTime(now)) {
            return new Batch(List.of(), List.of(), nextRoute);
        }
        List<Candidate> eligible = checked.stream().filter(candidate -> candidate.eligibleAt(now)).toList();
        List<Candidate> pending = eligible.stream().filter(Candidate::pending).sorted(OLDEST).toList();
        List<Candidate> available = eligible.stream().filter(candidate -> !candidate.pending()).toList();
        int capacity = Math.max(0, DAILY_LIMIT - Math.max(pending.size(), existingAssignments));
        Batch aging = pickAging(available, nextRoute, Math.min(capacity, AGING_LIMIT));
        List<Candidate> prioritized = available.stream()
            .filter(candidate -> !contains(aging.newRequests(), candidate.id()))
            .sorted(priorityOrder(minimumSample)).limit(capacity - aging.newRequests().size()).toList();
        return new Batch(pending.stream().limit(DAILY_LIMIT).toList(),
            Stream.concat(aging.newRequests().stream(), prioritized.stream()).toList(), aging.nextRoute());
    }

    private static Batch pickAging(List<Candidate> available, Route nextRoute, int limit) {
        Batch selected = new Batch(List.of(), List.of(), nextRoute);
        for (int slot = 0; slot < limit; slot++) {
            Batch previous = selected;
            Optional<Candidate> candidate =
                Stream.iterate(previous.nextRoute(), Route::next).limit(Route.values().length)
                .flatMap(route -> available.stream()
                    .filter(value -> value.route() == route && !contains(previous.newRequests(), value.id()))
                    .sorted(OLDEST).limit(1))
                .findFirst();
            if (candidate.isEmpty()) {
                break;
            }
            Candidate picked = candidate.orElseThrow();
            selected = new Batch(List.of(),
                Stream.concat(previous.newRequests().stream(), Stream.of(picked)).toList(), picked.route().next());
        }
        return selected;
    }

    private static boolean contains(List<Candidate> candidates, String id) {
        return candidates.stream().anyMatch(candidate -> candidate.id().equals(id));
    }

    private static Comparator<Candidate> priorityOrder(long minimumSample) {
        return Comparator.comparingInt((Candidate candidate) -> priority(candidate, minimumSample))
            .thenComparingDouble(candidate -> rate(candidate, minimumSample))
            .thenComparing(Comparator.comparingLong((Candidate candidate) -> sample(candidate, minimumSample)).reversed())
            .thenComparing(OLDEST);
    }

    private static int priority(Candidate candidate, long minimumSample) {
        Counts counts = candidate.counts();
        if (counts.attempted() >= minimumSample && counts.written() < counts.attempted()) {
            return 0;
        }
        if (counts.discovered() >= minimumSample && counts.mapped() < counts.discovered()) {
            return 1;
        }
        return 2;
    }

    private static double rate(Candidate candidate, long minimumSample) {
        return switch (priority(candidate, minimumSample)) {
            case 0 -> (double) candidate.counts().written() / candidate.counts().attempted();
            case 1 -> (double) candidate.counts().mapped() / candidate.counts().discovered();
            default -> 0;
        };
    }

    private static long sample(Candidate candidate, long minimumSample) {
        return switch (priority(candidate, minimumSample)) {
            case 0 -> candidate.counts().attempted();
            case 1 -> candidate.counts().discovered();
            default -> candidate.executions();
        };
    }
}
