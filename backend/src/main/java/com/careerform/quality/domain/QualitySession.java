package com.careerform.quality.domain;

import java.time.Instant;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("quality_sessions")
public record QualitySession(
    @Id String id,
    String csrfHash,
    String configurationKey,
    @Indexed(expireAfter = "0s") Instant expiresAt
) {
}
