package com.careerform.quality.dto.response;

import java.util.List;

import com.careerform.quality.service.QualityPublicLinks.Link;

public record RegistrySiteRow(
    String id,
    String site,
    String company,
    String homepage,
    List<RegistryRow> candidates,
    List<Link> links,
    boolean linksOverflow,
    List<RegistryRow> observations
) {
    public RegistrySiteRow {
        candidates = List.copyOf(candidates);
        links = List.copyOf(links);
        observations = List.copyOf(observations);
    }
}
