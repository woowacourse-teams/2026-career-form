package com.careerform.quality.repository;

import java.time.Duration;
import java.util.Optional;

import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;

import lombok.RequiredArgsConstructor;

import com.careerform.quality.service.QualityAccess.Session;
import com.careerform.quality.service.QualityAccess.SessionStore;

@RequiredArgsConstructor
public final class MongoQualitySessions implements SessionStore {
    private final MongoTemplate mongo;

    public void ensureIndexes() {
        mongo.indexOps(Session.class).createIndex(new Index().on("expiresAt",
        Sort.Direction.ASC).expire(Duration.ZERO));
    }

    @Override public Optional<Session> find(String id) {
        return Optional.ofNullable(mongo.findById(id, Session.class));
    }

    @Override public void save(Session session) { mongo.save(session); }

    @Override public void delete(String id) { mongo.remove(new Query(Criteria.where("_id").is(id)), Session.class); }
}
