package com.careerform.quality.dto;

import java.time.Instant;

import com.careerform.quality.QualityRegistry;
import com.careerform.quality.QualityRegistry.DeferReason;

public record QualityRegistryChangeRequest(
    Long fieldCount,
    String publicLink,
    DeferReason reason,
    Instant until,
    String claimant,
    Boolean dedicatedHost
) {
}
