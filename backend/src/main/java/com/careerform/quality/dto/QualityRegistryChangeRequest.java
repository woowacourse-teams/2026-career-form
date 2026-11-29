package com.careerform.quality.dto;

import java.time.Instant;

import com.careerform.quality.QualityRegistry;

public record QualityRegistryChangeRequest(
    Long fieldCount,
    String publicLink,
    QualityRegistry.DeferReason reason,
    Instant until,
    String claimant,
    Boolean dedicatedHost
) {
}
