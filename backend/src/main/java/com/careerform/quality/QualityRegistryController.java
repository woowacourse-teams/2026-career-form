package com.careerform.quality;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

import com.careerform.quality.QualityCandidateGroups.Site;
import com.careerform.quality.QualityPublicLinks.Link;
import com.careerform.quality.QualityRecord.Kind;
import com.careerform.quality.QualityRegistry.Candidate;
import com.careerform.quality.QualityRegistry.Confirmation;
import com.careerform.quality.QualityRegistry.Conflict;
import com.careerform.quality.QualityRegistry.DeferReason;
import com.careerform.quality.dto.QualityRegistryChangeRequest;

@RestController
@ConditionalOnProperty(prefix = "career-form.quality", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
public final class QualityRegistryController {
    private final QualityRegistry registry;
    private final QualityAccess access;

    public record Row(
        String id,
        String site,
        String structure,
        String route,
        String version,
        String homepage,
        String publicLink,
        Instant firstSeen,
        Instant lastSeen,
        QualityRegistry.Status status,
        QualitySite.Status identity,
        boolean recheck,
        boolean mine,
        String claimant,
        Instant claimExpiresAt,
        DeferReason deferReason,
        Instant deferredUntil,
        List<Confirmation> history,
        List<Link> links,
        boolean linksOverflow,
        boolean posting
    ) {
        public Row {
            history = List.copyOf(history);
            links = List.copyOf(links);
        }
    }

    public record Page(List<Row> items, boolean hasMore, long nextOffset) {
        public Page {
            items = List.copyOf(items);
        }
    }

    public record SiteRow(
        String id,
        String site,
        String company,
        String homepage,
        List<Row> candidates,
        List<Link> links,
        boolean linksOverflow,
        List<Row> observations
    ) {
        public SiteRow {
            candidates = List.copyOf(candidates);
            links = List.copyOf(links);
            observations = List.copyOf(observations);
        }
    }

    public record SitePage(List<SiteRow> items, boolean hasMore, long nextOffset) {
        public SitePage {
            items = List.copyOf(items);
        }
    }

    @GetMapping("/api/v1/quality/site-groups")
    public SitePage groups(
        @RequestParam(defaultValue = "PENDING") String status,
        @RequestParam(defaultValue = "0") long offset,
        @RequestParam(defaultValue = "50") int limit,
        HttpServletRequest request
    ) {
        if (limit < 1 || limit > 100 || offset < 0 || !List.of("PENDING", "COMPLETED", "ALL").contains(status)) {
            throw new IllegalArgumentException("Invalid page");
        }
        var grouped = QualityCandidateGroups.all(registry).stream()
            .filter(site -> status.equals("ALL") || site.completed(registry.time()) == status.equals("COMPLETED")).toList();
        return new SitePage(grouped.stream().skip(offset).limit(limit).map(site -> siteRow(site, request)).toList(),
            offset < grouped.size() && grouped.size() - offset > limit, offset + limit);
    }

    @GetMapping("/api/v1/quality/site-groups/{id}")
    public SiteRow groupDetails(@PathVariable String id, HttpServletRequest request) {
        var key = QualityCandidateGroups.groupKey(registry.record(id));
        return QualityCandidateGroups.all(registry).stream()
            .filter(site -> QualityCandidateGroups.groupKey(site.candidates().getFirst()).equals(key))
            .map(site -> siteRow(site, request)).findFirst().orElseThrow(Conflict::new);
    }

    private SiteRow siteRow(Site site, HttpServletRequest request) {
        var candidates = site.candidates().stream().map(record -> row(record, request)).toList();
        var links = QualityPublicLinks.combine(candidates.stream().flatMap(candidate -> candidate.links().stream()).toList(),
            candidates.stream().anyMatch(Row::linksOverflow));
        var group = site.candidates().getFirst().group();
        var company = group.identity() == QualitySite.Status.POLICY
            ? group.site().substring(group.site().indexOf("|company=") + 9)
            : null;
        var observations = registry.listRecords(null, 0, 10001).stream()
            .filter(record -> QualityCandidateGroups.groupKey(record)
                .equals(QualityCandidateGroups.groupKey(site.candidates().getFirst())))
            .filter(record -> !QualityPostings.urls(record).isEmpty()).map(record -> row(record, request)).toList();
        return new SiteRow(site.id(), candidates.getFirst().site(), company, candidates.getFirst().homepage(), candidates, links.links(),
            links.overflow(), observations);
    }

    @GetMapping("/api/v1/quality/sites")
    public Page list(
        @RequestParam(defaultValue = "PENDING") String status,
        @RequestParam(defaultValue = "0") long offset,
        @RequestParam(defaultValue = "50") int limit,
        HttpServletRequest request
    ) {
        var completed = switch (status) {
            case "PENDING" -> Boolean.FALSE;
            case "COMPLETED" -> Boolean.TRUE;
            case "ALL" -> null;
            default -> throw new IllegalArgumentException("Invalid list status");
        };
        var records = registry.page(completed, offset, limit);
        return new Page(records.stream().limit(limit).map(record -> row(record, request)).toList(), records.size() > limit,
            offset + limit);
    }

    @GetMapping("/api/v1/quality/sites/{id}")
    public List<Confirmation> history(@PathVariable String id) { return registry.candidate(id).history(); }

    @GetMapping("/api/v1/quality/sites/{id}/details")
    public Row details(@PathVariable String id, HttpServletRequest request) { return row(registry.record(id), request); }

    @PostMapping("/api/v1/quality/sites/{id}/{action}")
    public ResponseEntity<Void> change(
        @PathVariable String id,
        @PathVariable String action,
        @RequestBody(required = false) QualityRegistryChangeRequest change,
        HttpServletRequest request
    ) {
        var owner = QualityApiFilter.claimant(request);
        if (!access.validClaimant(owner)) { throw new IllegalArgumentException("Missing claimant"); }
        switch (action) {
            case "claim" -> registry.claim(id, owner, change == null ? null : change.claimant());
            case "release" -> registry.release(id, owner);
            case "reopen" -> registry.reopen(id, owner);
            case "confirm" -> {
                if (change == null || change.fieldCount() == null) { throw new IllegalArgumentException("Missing count"); }
                registry.confirm(id, owner, change.fieldCount(), change.publicLink(), Boolean.TRUE.equals(change.dedicatedHost()),
                    change.claimant());
            }
            case "defer" -> {
                if (change == null) { throw new IllegalArgumentException("Missing reason"); }
                registry.defer(id, owner, change.reason(), change.until());
            }
            default -> throw new IllegalArgumentException("Invalid action");
        }
        access.renewVerifiedClaimant(owner);
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(Conflict.class)
    public ResponseEntity<Map<String, String>> conflict() { return ResponseEntity.status(409).body(Map.of("error", "CANDIDATE_CHANGED")); }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> invalid() { return ResponseEntity.badRequest().body(Map.of("error", "INVALID_CHANGE")); }

    private Row row(QualityRecord record, HttpServletRequest request) {
        var candidate = (Candidate) record.payload();
        var session = QualityApiFilter.claimant(request);
        var now = registry.time();
        return new Row(candidate.id(), record.group().host(), record.group().structure(), record.group().route(), record.group().version(),
            candidate.homepage(), candidate.publicLink(), candidate.firstSeen(), candidate.lastSeen(), candidate.statusAt(now),
            record.group().identity(), candidate.recheck(),
            session != null && candidate.claimedAt(now) && access.validClaimant(session)
                && QualityProjection.digest(session).equals(candidate.claimOwner()),
            candidate.claimedAt(now) ? candidate.claimant() : null, candidate.claimExpiresAt(),
            candidate.deferReason(), candidate.deferredUntil(), candidate.history(), candidate.links(), candidate.linksOverflow(),
            record.kind() == Kind.POSTING);
    }
}
