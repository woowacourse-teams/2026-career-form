package com.careerform.quality.dto.response;

import java.time.Instant;
import java.util.List;

import com.careerform.quality.service.QualityPublicLinks.Link;
import com.careerform.quality.QualityRegistry;
import com.careerform.quality.QualityRegistry.Confirmation;
import com.careerform.quality.QualityRegistry.DeferReason;
import com.careerform.quality.domain.QualitySite;

public record RegistryRow(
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
    public RegistryRow {
        history = List.copyOf(history);
        links = List.copyOf(links);
    }
}
