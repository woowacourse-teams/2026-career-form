package com.careerform.quality.controller;

import java.time.Instant;

import jakarta.servlet.http.HttpServletRequest;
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

import com.careerform.quality.QualityRegistry;
import com.careerform.quality.domain.QualityDigest;
import com.careerform.quality.domain.QualityRecord;
import com.careerform.quality.domain.QualityRecord.Group;
import com.careerform.quality.domain.QualitySite;
import com.careerform.quality.filter.QualityApiFilter;
import com.careerform.quality.service.QualityAccess;
import com.careerform.quality.service.QualityCandidateGroups;
import com.careerform.quality.service.QualityCandidateGroups.Site;
import com.careerform.quality.domain.QualityRecord.Kind;
import com.careerform.quality.QualityRegistry.Candidate;
import com.careerform.quality.QualityRegistry.Confirmation;
import com.careerform.quality.QualityRegistry.Conflict;
import com.careerform.quality.dto.request.QualityRegistryChangeRequest;
import com.careerform.quality.dto.response.RegistryPage;
import com.careerform.quality.dto.response.RegistryRow;
import com.careerform.quality.dto.response.RegistrySitePage;
import com.careerform.quality.dto.response.RegistrySiteRow;
import com.careerform.quality.service.QualityPostings;
import com.careerform.quality.service.QualityPublicLinks;
import com.careerform.quality.service.QualityPublicLinks.Observed;

@RestController
@ConditionalOnProperty(prefix = "career-form.quality", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
public final class QualityRegistryController {
    private final QualityRegistry registry;
    private final QualityAccess access;

    @GetMapping("/api/v1/quality/site-groups")
    public RegistrySitePage groups(
        @RequestParam(defaultValue = "PENDING") String status,
        @RequestParam(defaultValue = "0") long offset,
        @RequestParam(defaultValue = "50") int limit,
        HttpServletRequest request
    ) {
        if (limit < 1 || limit > 100 || offset < 0 || !List.of("PENDING", "COMPLETED", "ALL").contains(status)) {
            throw new IllegalArgumentException("Invalid page");
        }
        List<Site> grouped = QualityCandidateGroups.all(registry).stream()
            .filter(site -> status.equals("ALL") || site.completed(registry.time()) == status.equals("COMPLETED")).toList();
        return new RegistrySitePage(grouped.stream().skip(offset).limit(limit).map(site -> siteRow(site, request)).toList(),
            offset < grouped.size() && grouped.size() - offset > limit, offset + limit);
    }

    @GetMapping("/api/v1/quality/site-groups/{id}")
    public RegistrySiteRow groupDetails(@PathVariable String id, HttpServletRequest request) {
        String key = QualityCandidateGroups.groupKey(registry.record(id));
        return QualityCandidateGroups.all(registry).stream()
            .filter(site -> QualityCandidateGroups.groupKey(site.candidates().getFirst()).equals(key))
            .map(site -> siteRow(site, request)).findFirst().orElseThrow(Conflict::new);
    }

    private RegistrySiteRow siteRow(Site site, HttpServletRequest request) {
        List<RegistryRow> candidates = site.candidates().stream().map(record -> row(record, request)).toList();
        Observed links =
            QualityPublicLinks.combine(candidates.stream().flatMap(candidate -> candidate.links().stream()).toList(),
            candidates.stream().anyMatch(RegistryRow::linksOverflow));
        Group group = site.candidates().getFirst().group();
        String company = group.identity() == QualitySite.Status.POLICY
            ? group.site().substring(group.site().indexOf("|company=") + 9)
            : null;
        List<RegistryRow> observations = registry.listRecords(null, 0, 10001).stream()
            .filter(record -> QualityCandidateGroups.groupKey(record)
                .equals(QualityCandidateGroups.groupKey(site.candidates().getFirst())))
            .filter(record -> !QualityPostings.urls(record).isEmpty()).map(record -> row(record, request)).toList();
        return new RegistrySiteRow(site.id(), candidates.getFirst().site(), company, candidates.getFirst().homepage(), candidates,
            links.links(), links.overflow(), observations);
    }

    @GetMapping("/api/v1/quality/sites")
    public RegistryPage list(
        @RequestParam(defaultValue = "PENDING") String status,
        @RequestParam(defaultValue = "0") long offset,
        @RequestParam(defaultValue = "50") int limit,
        HttpServletRequest request
    ) {
        Boolean completed = switch (status) {
            case "PENDING" -> Boolean.FALSE;
            case "COMPLETED" -> Boolean.TRUE;
            case "ALL" -> null;
            default -> throw new IllegalArgumentException("Invalid list status");
        };
        List<QualityRecord> records = registry.page(completed, offset, limit);
        return new RegistryPage(records.stream().limit(limit).map(record -> row(record, request)).toList(), records.size() > limit,
            offset + limit);
    }

    @GetMapping("/api/v1/quality/sites/{id}")
    public List<Confirmation> history(@PathVariable String id) { return registry.candidate(id).history(); }

    @GetMapping("/api/v1/quality/sites/{id}/details")
    public RegistryRow details(@PathVariable String id, HttpServletRequest request) { return row(registry.record(id), request); }

    @PostMapping("/api/v1/quality/sites/{id}/{action}")
    public ResponseEntity<Void> change(
        @PathVariable String id,
        @PathVariable String action,
        @RequestBody(required = false) QualityRegistryChangeRequest change,
        HttpServletRequest request
    ) {
        String owner = QualityApiFilter.claimant(request);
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

    private RegistryRow row(QualityRecord record, HttpServletRequest request) {
        Candidate candidate = (Candidate) record.payload();
        String session = QualityApiFilter.claimant(request);
        Instant now = registry.time();
        return new RegistryRow(candidate.id(), record.group().host(), record.group().structure(), record.group().route(),
            record.group().version(),
            candidate.homepage(), candidate.publicLink(), candidate.firstSeen(), candidate.lastSeen(), candidate.statusAt(now),
            record.group().identity(), candidate.recheck(),
            session != null && candidate.claimedAt(now) && access.validClaimant(session)
                && QualityDigest.of(session).equals(candidate.claimOwner()),
            candidate.claimedAt(now) ? candidate.claimant() : null, candidate.claimExpiresAt(),
            candidate.deferReason(), candidate.deferredUntil(), candidate.history(), candidate.links(), candidate.linksOverflow(),
            record.kind() == Kind.POSTING);
    }
}
