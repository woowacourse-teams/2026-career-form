package com.careerform.quality.repository;

import java.util.Optional;

import com.careerform.quality.domain.QualitySession;

public interface QualitySessionStore {
    Optional<QualitySession> find(String id);

    void save(QualitySession session);

    void delete(String id);
}
