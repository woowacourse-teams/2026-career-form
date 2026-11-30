package com.careerform.quality.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

import lombok.RequiredArgsConstructor;

import com.careerform.quality.QualityRegistry;
import com.careerform.quality.domain.QualityProjection;
import com.careerform.quality.domain.QualityRecord;
import com.careerform.quality.domain.QualitySite;
import com.careerform.quality.repository.QualityStore;
import com.careerform.quality.service.QualityPublicLinks.Link;
import com.careerform.quality.domain.QualityRecord.Group;
import com.careerform.quality.domain.QualityRecord.Kind;
import com.careerform.quality.QualityRegistry.Candidate;
import com.careerform.quality.QualityRegistry.Conflict;
import com.careerform.quality.repository.QualityStore.Query;

@RequiredArgsConstructor
public final class QualityPostings {
    private final QualityStore store;
    private final Clock clock;
    private final String environment;

    public static List<String> urls(QualityRecord record) {
        var candidate = (Candidate) record.payload();
        return Stream.concat(candidate.links().stream().map(Link::url), Stream.of(candidate.publicLink()))
            .map(url -> QualityPublicLinks.validate(record.group().host(), url))
            .filter(Objects::nonNull)
            .distinct()
            .toList();
    }

    public static String id(QualityRecord record, String url) {
        return id(record.group(), url);
    }

    public static String id(Group group, String url) {
        var site = group.identity() == QualitySite.Status.POLICY ? group.site() : group.host();
        return "candidate_" + QualityProjection.digest("posting-v1|" + group.environment() + "|" + site + "|" + url);
    }

    public void observe(QualityRecord source, String url, Instant at) {
        var id = id(source, url);
        var group = source.group();
        for (var attempt = 0; attempt < 5; attempt++) {
            var previous = store.find(id, clock.instant());
            if (previous.isEmpty()) {
                var candidate = Candidate.of(id, "https://" + group.host() + "/", url, at, at,
                    QualityRegistry.Status.WAITING, false, !((Candidate) source.payload()).history().isEmpty(),
                    null, null, null, null, null, List.of(), List.of(Link.of(url, at, at)), false);
                var scope = Group.of(environment, group.site(), "POSTING", group.route(), group.version(), group.host(),
                    group.identity());
                if (store.insert(new QualityRecord(id, Kind.POSTING, scope, 0, clock.instant(), null, candidate))) {
                    return;
                }
            } else {
                var record = previous.orElseThrow();
                var candidate = (Candidate) record.payload();
                var links = QualityPublicLinks.observe(candidate.links(), false, group.host(), url, at);
                var next = Candidate.of(id, candidate.homepage(), url,
                    candidate.firstSeen().isBefore(at) ? candidate.firstSeen() : at,
                    candidate.lastSeen().isAfter(at) ? candidate.lastSeen() : at,
                    candidate.status(), candidate.requested(), candidate.recheck(), candidate.claimOwner(), candidate.claimant(),
                    candidate.claimExpiresAt(),
                    candidate.deferReason(), candidate.deferredUntil(), candidate.history(), links.links(), false);
                if (store.replace(record, record.withPayload(next))) { return; }
            }
        }
        throw new Conflict();
    }

    public Optional<QualityRecord> state(QualityRecord source) {
        var urls = urls(source);
        return urls.size() == 1 ? store.find(id(source, urls.getFirst()), clock.instant()) : Optional.empty();
    }

    public Optional<QualityRecord> confirmation(QualityRecord source, Instant at) {
        var candidate = (Candidate) source.payload();
        var urls = urls(source);
        if (candidate.linksOverflow() || urls.size() != 1) { return Optional.empty(); }
        return store.find(id(source, urls.getFirst()), clock.instant())
            .filter(record -> ((Candidate) record.payload()).status() == QualityRegistry.Status.COMPLETED)
            .filter(record -> ((Candidate) record.payload()).history().stream()
                .anyMatch(value -> !value.confirmedAt().isAfter(at)));
    }

    public List<QualityRecord> workRecords(List<QualityRecord> observations) {
        if (observations.size() > 10000) { throw new IllegalArgumentException("Posting observation capacity exceeded"); }
        var known = store.list(Query.of(Kind.POSTING, environment, null, null, null, null, null, 0, 10001),
            clock.instant());
        var expected = Stream.concat(known.stream().map(QualityRecord::id), observations.stream()
            .flatMap(record -> urls(record).stream().map(url -> id(record, url)))).distinct().limit(10001).count();
        if (expected > 10000) { throw new IllegalArgumentException("Posting confirmation capacity exceeded"); }
        for (var record : observations) {
            var candidate = (Candidate) record.payload();
            for (var url : urls(record)) {
                var observed = candidate.links().stream().filter(link -> link.url().equals(url)).findFirst();
                var at = observed.map(Link::lastSeen).orElse(candidate.lastSeen());
                var existing = store.find(id(record, url), clock.instant());
                if (existing.isEmpty() || ((Candidate) existing.orElseThrow().payload()).lastSeen().isBefore(at)) {
                    observe(record, url, at);
                }
            }
        }
        var postings = store.list(Query.of(Kind.POSTING, environment, null, null, null, null, null, 0, 10001),
            clock.instant());
        if (postings.size() > 10000) { throw new IllegalArgumentException("Posting confirmation capacity exceeded"); }
        return Stream.concat(postings.stream(), observations.stream().filter(record -> urls(record).isEmpty())).toList();
    }
}
