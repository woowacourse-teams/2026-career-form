package com.careerform.quality;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.careerform.quality.QualityCollectionService.SnapshotLink;
import com.careerform.quality.domain.QualityProjection;
import com.careerform.quality.domain.QualityRecord;
import com.careerform.quality.domain.QualitySite;
import com.careerform.quality.repository.QualityStore;
import com.careerform.quality.service.QualityAssignments;
import com.careerform.quality.service.QualityPostings;
import com.careerform.quality.service.QualityPublicLinks;
import com.careerform.quality.service.QualityPublicLinks.Link;
import com.careerform.quality.domain.QualityRecord.Group;
import com.careerform.quality.domain.QualityRecord.Kind;
import com.careerform.quality.repository.QualityStore.Query;
import com.careerform.quality.service.QualityPublicLinks.Observed;

public final class QualityRegistry {
    private final QualityStore store;
    private final Clock clock;
    private final String environment;
    private final QualityPostings postings;

    public QualityRegistry(QualityStore store, Clock clock, String environment) {
        this.store = store;
        this.clock = clock;
        this.environment = environment;
        this.postings = new QualityPostings(store, clock, environment);
    }

    public enum Status { WAITING, REQUESTED, CLAIMED, DEFERRED, COMPLETED }

    public enum DeferReason { LOGIN_REQUIRED, LINK_UNAVAILABLE, SITE_UNAVAILABLE, TIME_REQUIRED, OTHER }

    public static final class Conflict extends RuntimeException {
        public Conflict() {
            super("Quality candidate changed");
        }
    }

    public record Confirmation(long fieldCount, Instant confirmedAt, String publicLink, String confirmedBy) {
        public Confirmation(long fieldCount, Instant confirmedAt, String publicLink) {
            this(fieldCount, confirmedAt, publicLink, null);
        }
    }

    public record HostReference(String host, String structure, List<Confirmation> history) {
        public HostReference {
            history = List.copyOf(history);
        }
        public Confirmation confirmation() { return history.getLast(); }
    }

    public record Candidate(
        String id,
        String homepage,
        String publicLink,
        Instant firstSeen,
        Instant lastSeen,
        Status status,
        boolean requested,
        boolean recheck,
        String claimOwner,
        String claimant,
        Instant claimExpiresAt,
        DeferReason deferReason,
        Instant deferredUntil,
        List<Confirmation> history,
        List<Link> links,
        Boolean linksOverflow
    ) {
        public Candidate {
            history = List.copyOf(history);
            links = links == null ? List.of() : List.copyOf(links);
            linksOverflow = Boolean.TRUE.equals(linksOverflow);
        }
        public Candidate(
            String id,
            String homepage,
            String publicLink,
            Instant firstSeen,
            Instant lastSeen,
            Status status,
            boolean requested,
            boolean recheck,
            String claimOwner,
            String claimant,
            Instant claimExpiresAt,
            DeferReason deferReason,
            Instant deferredUntil,
            List<Confirmation> history
        ) {
            this(id, homepage, publicLink, firstSeen, lastSeen, status, requested, recheck, claimOwner, claimant,
                claimExpiresAt, deferReason, deferredUntil, history, List.of(), false);
        }

        public boolean claimedAt(Instant now) { return claimOwner != null && claimExpiresAt != null && now.isBefore(claimExpiresAt); }

        public Status statusAt(Instant now) {
            if (status == Status.CLAIMED && !claimedAt(now)) { return requested ? Status.REQUESTED : Status.WAITING; }
            if (status == Status.DEFERRED && !now.isBefore(deferredUntil)) { return Status.WAITING; }
            if (status == Status.WAITING && requested) { return Status.REQUESTED; }
            return status;
        }

        public static Candidate of(
            String id,
            String homepage,
            String publicLink,
            Instant firstSeen,
            Instant lastSeen,
            Status status,
            boolean requested,
            boolean recheck,
            String claimOwner,
            String claimant,
            Instant claimExpiresAt,
            DeferReason deferReason,
            Instant deferredUntil,
            List<Confirmation> history,
            List<Link> links,
            Boolean linksOverflow
        ) {
            return new Candidate(
                id, homepage, publicLink, firstSeen, lastSeen, status, requested, recheck, claimOwner, claimant,
                claimExpiresAt, deferReason, deferredUntil, history, links, linksOverflow);
        }
    }

    public Candidate observe(Group group) {
        return observe(group, clock.instant());
    }

    public Candidate observe(Group group, Instant observedAt) {
        String id = id(group);
        Instant now = clock.instant();
        Optional<QualityRecord> found = store.find(id, now);
        if (found.isEmpty()) {
            boolean recheck = listRecords(group.host(), 0, 10001).stream()
                .anyMatch(record -> ((Candidate) record.payload()).status() == Status.COMPLETED);
            Optional<HostReference> known = group.identity() == QualitySite.Status.MANUAL
                ? hostReference(group.host(), group.structure())
                : Optional.<HostReference>empty();
            Candidate candidate = new Candidate(id, "https://" + group.host() + "/",
                known.map(value -> value.confirmation().publicLink()).orElse(null), observedAt, observedAt,
                known.isPresent() ? Status.COMPLETED : Status.WAITING,
                false, recheck, null, null, null, null, null, known.map(HostReference::history).orElse(List.of()));
            if (store.insert(new QualityRecord(id, Kind.CANDIDATE, group, 0, now, null, candidate))) {
                return candidate;
            }
        }
        return update(id, candidate -> new Candidate(candidate.id(), candidate.homepage(), candidate.publicLink(),
            candidate.firstSeen().isBefore(observedAt) ? candidate.firstSeen() : observedAt,
            candidate.lastSeen().isAfter(observedAt) ? candidate.lastSeen() : observedAt,
            candidate.status(), candidate.requested(), candidate.recheck(), candidate.claimOwner(), candidate.claimant(),
            candidate.claimExpiresAt(), candidate.deferReason(),
            candidate.deferredUntil(), candidate.history(), candidate.links(), candidate.linksOverflow()));
    }

    public Candidate observe(Group group, Instant observedAt, String publicLink) {
        Candidate observed = observe(group, observedAt);
        if (QualityPublicLinks.validate(group.host(), publicLink) == null) { return observed; }
        Candidate result = update(observed.id(), candidate -> {
            Observed links =
                QualityPublicLinks.observe(candidate.links(), candidate.linksOverflow(), group.host(), publicLink, observedAt);
            return new Candidate(candidate.id(), candidate.homepage(), candidate.publicLink(), candidate.firstSeen(), candidate.lastSeen(),
                candidate.status(), candidate.requested(), candidate.recheck(), candidate.claimOwner(), candidate.claimant(),
                candidate.claimExpiresAt(), candidate.deferReason(), candidate.deferredUntil(), candidate.history(), links.links(),
                links.overflow());
        });
        postings.observe(record(observed.id()), publicLink, observedAt);
        return result;
    }

    public Candidate claim(String id, String owner) {
        return claim(id, owner, "팀원");
    }

    public Candidate claim(String id, String owner, String name) {
        String claimant = claimantLabel(name);
        return update(id, candidate -> {
            owned(candidate, owner);
            if (candidate.status() == Status.COMPLETED) { throw new Conflict(); }
            Candidate next =
                copy(candidate, Status.CLAIMED, ownerHash(owner), clock.instant().plusSeconds(86400), null, null,
                candidate.history(), candidate.publicLink());
            return new Candidate(next.id(), next.homepage(), next.publicLink(), next.firstSeen(), next.lastSeen(), next.status(),
                next.requested(), next.recheck(), next.claimOwner(), claimant, next.claimExpiresAt(), next.deferReason(),
                next.deferredUntil(), next.history(), next.links(), next.linksOverflow());
        });
    }

    public Candidate release(String id, String owner) {
        List<Candidate> claims = legacyClaims(candidate(id));
        Candidate released = update(id, candidate -> {
            owned(candidate, owner);
            if (candidate.status() == Status.COMPLETED) { throw new Conflict(); }
            return copy(candidate, Status.WAITING, null, null, null, null, candidate.history(), candidate.publicLink());
        });
        for (Candidate claim : claims) { release(claim.id(), owner); }
        return released;
    }

    public Candidate request(String id) {
        return update(id, candidate -> candidate.statusAt(clock.instant()) == Status.WAITING
            ? copy(candidate, Status.REQUESTED, null, null, null, null, candidate.history(), candidate.publicLink()) : candidate);
    }

    public Candidate confirm(String id, String owner, long count, String publicLink) {
        return confirm(id, owner, count, publicLink, false);
    }

    public Candidate confirm(String id, String owner, long count, String publicLink, boolean dedicatedHost) {
        return confirm(id, owner, count, publicLink, dedicatedHost, null);
    }

    public Candidate confirm(String id, String owner, long count, String publicLink, boolean dedicatedHost, String name) {
        if (count < 0 || count > 10000) { throw new IllegalArgumentException("Invalid reference count"); }
        QualityRecord previous = record(id);
        String link = safeLink(previous.group().host(), publicLink);
        if (previous.kind() == Kind.POSTING && !((Candidate) previous.payload()).publicLink().equals(link)) {
            throw new IllegalArgumentException("Posting link must match confirmation");
        }
        Confirmation confirmation = new Confirmation(count, clock.instant(), link,
            claimantLabel(name == null ? ((Candidate) previous.payload()).claimant() : name));
        Candidate completed = update(id, candidate -> {
            owned(candidate, owner);
            if (candidate.status() == Status.COMPLETED) { throw new Conflict(); }
            return copy(candidate, Status.COMPLETED, null, null, null, null,
                Stream.concat(candidate.history().stream(), Stream.of(confirmation)).toList(),
                link == null ? candidate.publicLink() : link);
        });
        store.insert(new QualityRecord("confirmation_" + UUID.randomUUID(), Kind.CONFIRMATION, previous.group(),
            0, confirmation.confirmedAt(), null, confirmation));
        if (dedicatedHost && previous.kind() == Kind.CANDIDATE) { saveHostReference(previous.group(), confirmation); }
        return completed;
    }

    public Candidate reopen(String id, String owner) {
        return update(id, candidate -> {
            owned(candidate, owner);
            return copy(candidate, Status.WAITING, null, null, null, null, candidate.history(), candidate.publicLink());
        });
    }

    public Candidate defer(String id, String owner, DeferReason reason, Instant until) {
        Instant now = clock.instant();
        Instant target = until == null ? now.plusSeconds(7 * 86400) : until;
        if (reason == null || !target.isAfter(now) || target.isAfter(now.plusSeconds(30 * 86400))) {
            throw new IllegalArgumentException("Invalid deferral");
        }
        List<Candidate> claims = legacyClaims(candidate(id));
        Candidate deferred = update(id, candidate -> {
            owned(candidate, owner);
            if (candidate.status() == Status.COMPLETED) { throw new Conflict(); }
            return copy(candidate, Status.DEFERRED, null, null, reason, target, candidate.history(), candidate.publicLink());
        });
        for (Candidate claim : claims) { defer(claim.id(), owner, reason, target); }
        return deferred;
    }

    public record Reference(Long count, boolean compatible) { }

    public Reference executionReference(Group group, Instant at, List<SnapshotLink> links) {
        List<String> identities = links.stream().map(SnapshotLink::postingId).filter(Objects::nonNull).distinct()
            .toList();
        if (identities.isEmpty()) {
            Long count = legacyReference(group, at).orElse(null);
            Optional<QualityRecord> source = store.find(id(group), clock.instant());
            return new Reference(count, source.map(record -> QualityPostings.urls(record).isEmpty()).orElse(true));
        }
        if (identities.size() != 1) { return new Reference(null, false); }
        Optional<QualityRecord> posting = store.find(identities.getFirst(), clock.instant())
            .filter(record -> record.kind() == Kind.POSTING && record.group().environment().equals(environment));
        Long count =
            posting.map(record -> (Candidate) record.payload()).filter(candidate -> candidate.status() == Status.COMPLETED)
            .flatMap(candidate -> candidate.history().stream().filter(item -> !item.confirmedAt().isAfter(at))
                .max(Comparator.comparing(Confirmation::confirmedAt))).map(Confirmation::fieldCount).orElse(null);
        boolean compatible =
            count != null && links.stream().allMatch(link -> identities.getFirst().equals(link.postingId())
            && link.baseline() != null && link.baseline().compatible() && link.baseline().fieldCount() == count);
        return new Reference(count, compatible);
    }

    public Optional<Long> reference(Group group, Instant at) {
        Optional<QualityRecord> source = store.find(id(group), clock.instant());
        Optional<QualityRecord> postingState = source.flatMap(postings::state);
        if (postingState.isPresent() && !((Candidate) postingState.orElseThrow().payload()).history().isEmpty()
            && ((Candidate) postingState.orElseThrow().payload()).status() != Status.COMPLETED) {
            return Optional.empty();
        }
        Optional<QualityRecord> posting = source.flatMap(record -> postings.confirmation(record, at));
        if (posting.isPresent()) {
            return ((Candidate) posting.orElseThrow().payload()).history().stream().filter(item -> !item.confirmedAt().isAfter(at))
                .max(Comparator.comparing(Confirmation::confirmedAt)).map(Confirmation::fieldCount);
        }
        return legacyReference(group, at);
    }

    private Optional<Long> legacyReference(Group group, Instant at) {
        if (group.identity() == QualitySite.Status.MANUAL) {
            return hostReference(group.host(), group.structure()).flatMap(reference -> reference.history().stream()
                .filter(item -> !item.confirmedAt().isAfter(at))
                .reduce((first, next) -> first.confirmedAt().isAfter(next.confirmedAt()) ? first : next)
                .map(Confirmation::fieldCount));
        }
        return store.find(id(group), clock.instant()).map(record -> (Candidate) record.payload())
            .filter(candidate -> !candidate.linksOverflow()
                && candidate.links().stream().filter(link -> !link.firstSeen().isAfter(at)).count() <= 1)
            .flatMap(candidate -> candidate.history().stream()
                .filter(item -> !item.confirmedAt().isAfter(at) && matchesObservedLink(candidate, item, at))
                .reduce((first, next) -> first.confirmedAt().isAfter(next.confirmedAt()) ? first : next).map(Confirmation::fieldCount));
    }

    private boolean matchesObservedLink(Candidate candidate, Confirmation confirmation, Instant at) {
        Optional<Link> observed = candidate.links().stream().filter(link -> !link.firstSeen().isAfter(at)).findFirst();
        return observed.map(link -> confirmation.publicLink() != null ? confirmation.publicLink().equals(link.url())
            : !link.firstSeen().isAfter(confirmation.confirmedAt())).orElse(true);
    }

    public List<QualityRecord> listRecords(String site, long offset, int limit) {
        return store.list(Query.of(Kind.CANDIDATE, environment, site, null, null, null, null, offset, limit),
            clock.instant());
    }

    public List<QualityRecord> page(Boolean completed, long offset, int limit) {
        if (limit < 1 || limit > 100 || offset < 0) { throw new IllegalArgumentException("Invalid page"); }
        return store.list(Query.of(Kind.CANDIDATE, environment, null, null, null, null, null, offset, limit + 1,
            completed), clock.instant());
    }

    public Candidate candidate(String id) { return (Candidate) record(id).payload(); }

    public Instant time() { return clock.instant(); }

    public boolean dedicated(String host, String structure) { return hostReference(host, structure).isPresent(); }

    private Optional<HostReference> hostReference(String host, String structure) {
        return store.find(hostReferenceId(host, structure), clock.instant()).filter(record -> record.payload() instanceof HostReference)
            .map(record -> (HostReference) record.payload());
    }

    private String hostReferenceId(String host, String structure) {
        return "host_reference_" + QualityProjection.digest(environment + "|" + host + "|" + structure);
    }

    private void saveHostReference(Group group, Confirmation confirmation) {
        String id = hostReferenceId(group.host(), group.structure());
        for (int attempt = 0; attempt < 5; attempt++) {
            Optional<QualityRecord> previous = store.find(id, clock.instant());
            List<Confirmation> history =
                previous.map(record -> ((HostReference) record.payload()).history()).orElse(List.of());
            HostReference reference =
                new HostReference(group.host(), group.structure(), Stream.concat(history.stream(), Stream.of(confirmation))
                .distinct().sorted(Comparator.comparing(Confirmation::confirmedAt)).toList());
            if (previous.isEmpty()) {
                if (store.insert(new QualityRecord(id, Kind.CONFIRMATION, group, 0, clock.instant(), null,
                reference))) {
                    return;
                }
            } else if (store.replace(previous.orElseThrow(), previous.orElseThrow().withPayload(reference))) { return; }
        }
        throw new Conflict();
    }

    private Candidate update(String id, UnaryOperator<Candidate> change) {
        for (int attempt = 0; attempt < 5; attempt++) {
            QualityRecord previous = record(id);
            Candidate next = change.apply((Candidate) previous.payload());
            if (store.replace(previous, previous.withPayload(next))) { return next; }
        }
        throw new Conflict();
    }

    public List<QualityRecord> workRecords() {
        List<QualityRecord> observations = listRecords(null, 0, 10001);
        Map<String, List<Candidate>> claims =
            observations.stream().filter(record -> ((Candidate) record.payload()).claimedAt(clock.instant())
                || ((Candidate) record.payload()).statusAt(clock.instant()) == Status.REQUESTED)
            .flatMap(record -> QualityPostings.urls(record).stream()
                .map(url -> Map.entry(QualityPostings.id(record, url), (Candidate) record.payload())))
            .collect(Collectors.groupingBy(Map.Entry::getKey,
                Collectors.mapping(Map.Entry::getValue, Collectors.toList())));
        return postings.workRecords(observations).stream().map(record -> display(record, claims.getOrDefault(record.id(), List.of())))
            .toList();
    }

    public int assignedCount() {
        List<QualityRecord> work = workRecords();
        return QualityAssignments.count(work, listRecords(null, 0, 10001), clock.instant());
    }

    private List<Candidate> legacyClaims(Candidate candidate) {
        if (!candidate.history().isEmpty() || record(candidate.id()).kind() != Kind.POSTING) { return List.of(); }
        return listRecords(null, 0, 10001).stream()
            .filter(record -> QualityPostings.urls(record).stream()
                .anyMatch(url -> QualityPostings.id(record, url).equals(candidate.id())))
            .map(record -> (Candidate) record.payload())
            .filter(value -> value.claimedAt(clock.instant()) || value.statusAt(clock.instant()) == Status.REQUESTED)
            .toList();
    }

    private QualityRecord display(QualityRecord record, List<Candidate> claims) {
        Candidate candidate = (Candidate) record.payload();
        if (record.kind() != Kind.POSTING || !candidate.history().isEmpty()) { return record; }
        if (claims.isEmpty() || candidate.claimedAt(clock.instant()) || candidate.statusAt(clock.instant()) == Status.DEFERRED) {
            return record;
        }
        List<String> owners =
            claims.stream().filter(value -> value.claimedAt(clock.instant())).map(Candidate::claimOwner).distinct().toList();
        Instant expiry =
            claims.stream().map(Candidate::claimExpiresAt).filter(Objects::nonNull).max(Instant::compareTo).orElse(null);
        Candidate shown =
            new Candidate(candidate.id(), candidate.homepage(), candidate.publicLink(), candidate.firstSeen(), candidate.lastSeen(),
            owners.isEmpty() ? Status.REQUESTED : Status.CLAIMED, true, candidate.recheck(),
            owners.isEmpty() ? null : owners.size() == 1 ? owners.getFirst() : "LEGACY_CLAIM_CONFLICT",
            owners.isEmpty()
                ? null
                : owners.size() == 1
                    ? claims.stream().filter(value -> value.claimedAt(clock.instant())).findFirst().orElseThrow().claimant()
                    : "기존 담당 충돌, 해제 후 재확인",
            expiry,
            candidate.deferReason(), candidate.deferredUntil(), candidate.history(), candidate.links(), candidate.linksOverflow());
        return new QualityRecord(record.id(), record.kind(), record.group(), record.revision(), record.createdAt(), record.expiresAt(),
            shown);
    }

    public QualityRecord record(String id) {
        return store.find(id, clock.instant())
            .filter(record -> (record.kind() == Kind.CANDIDATE || record.kind() == Kind.POSTING)
                && record.group().environment().equals(environment))
            .orElseThrow(Conflict::new);
    }

    private void owned(Candidate candidate, String owner) {
        if (candidate.claimedAt(clock.instant()) && !candidate.claimOwner().equals(ownerHash(owner))) { throw new Conflict(); }
        if (legacyClaims(candidate).stream().filter(value -> value.claimedAt(clock.instant()))
            .anyMatch(value -> !value.claimOwner().equals(ownerHash(owner)))) {
            throw new Conflict();
        }
        QualityRecord source = record(candidate.id());
        if (source.kind() == Kind.CANDIDATE && QualityPostings.urls(source).stream()
            .map(url -> store.find(QualityPostings.id(source, url), clock.instant())).flatMap(Optional::stream)
            .map(record -> (Candidate) record.payload()).filter(value -> value.claimedAt(clock.instant()))
            .anyMatch(value -> !value.claimOwner().equals(ownerHash(owner)))) {
            throw new Conflict();
        }
    }

    private String claimantLabel(String name) {
        String label = name == null || name.isBlank() ? "팀원" : name.trim();
        if (!label.matches("[\\p{L}\\p{N} _.-]{1,40}")) { throw new IllegalArgumentException("Invalid claimant label"); }
        return label;
    }

    private String ownerHash(String owner) {
        if (owner == null || owner.isBlank()) { throw new IllegalArgumentException("Missing claimant"); }
        return QualityProjection.digest(owner);
    }

    private String id(Group group) {
        return "candidate_" + QualityProjection.digest(group.environment() + "|" + group.site() + "|" + group.structure());
    }

    private Candidate copy(
        Candidate source,
        Status status,
        String owner,
        Instant claimExpiresAt,
        DeferReason reason,
        Instant until,
        List<Confirmation> history,
        String publicLink
    ) {
        return new Candidate(source.id(), source.homepage(), publicLink, source.firstSeen(), source.lastSeen(), status,
            status == Status.REQUESTED || (status == Status.CLAIMED || status == Status.WAITING) && source.requested(),
            source.recheck(), owner, status == Status.CLAIMED ? source.claimant() : null, claimExpiresAt, reason, until, history,
            source.links(), source.linksOverflow());
    }

    private String safeLink(String host, String link) {
        if (link == null || link.isBlank()) { return null; }
        if (link.length() > 1024) { throw new IllegalArgumentException("Invalid public link"); }
        URI uri = URI.create(link);
        if (!"https".equals(uri.getScheme()) || !host.equalsIgnoreCase(uri.getHost()) || uri.getUserInfo() != null
            || uri.getRawQuery() != null || uri.getRawFragment() != null || uri.getPort() != -1 && uri.getPort() != 443
            || uri.getRawPath() == null || !uri.getRawPath().matches("/[A-Za-z0-9/_.-]*")
            || Stream.of(uri.getRawPath().split("/"))
                .anyMatch(part -> part.length() > 32 || part.matches("(?i)[0-9a-f]{32}|[0-9a-f-]{36}"))) {
            throw new IllegalArgumentException("Invalid public link");
        }
        return uri.normalize().toASCIIString();
    }
}
