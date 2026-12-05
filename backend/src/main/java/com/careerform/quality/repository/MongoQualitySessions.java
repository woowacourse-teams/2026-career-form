package com.careerform.quality.repository;

import java.time.Duration;
import java.util.Optional;

import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;

import lombok.RequiredArgsConstructor;
import com.careerform.quality.domain.QualitySession;

@RequiredArgsConstructor
public final class MongoQualitySessions implements QualitySessionStore {
    private final MongoTemplate mongo;

    public void ensureIndexes() {
        mongo.indexOps(QualitySession.class).createIndex(new Index().on("expiresAt",
        Sort.Direction.ASC).expire(Duration.ZERO));
    }

    @Override public Optional<QualitySession> find(String id) {
        return Optional.ofNullable(mongo.findById(id, QualitySession.class));
    }

    @Override public void save(QualitySession session) { mongo.save(session); }

    @Override public void delete(String id) { mongo.remove(new Query(Criteria.where("_id").is(id)), QualitySession.class); }
}
