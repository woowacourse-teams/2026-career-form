package com.careerform.quality.repository.review;

import java.util.List;
import java.util.Optional;

import org.bson.Document;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

import lombok.RequiredArgsConstructor;

import com.careerform.quality.domain.review.ObservationSummary;
import com.careerform.quality.domain.review.PolicyVersion;
import com.careerform.quality.domain.review.ReviewDaily;
import com.careerform.quality.domain.review.SiteObservation;
import com.careerform.quality.domain.review.SitePolicy;

/**
 * MongoDB의 검토 저장소. 만료 인덱스를 두지 않아 관측과 정책이 자동으로 지워지지 않는다.
 * 사람의 결정을 담는 쓰기는 저널 기록을 기다리는 접근으로 보낸다.
 */
@RequiredArgsConstructor
public final class MongoReviewStore implements ReviewStore {

    private static final String ID = "_id";
    private static final String SITE_ID = "siteId";
    private static final String GENERATION = "generation";
    private static final String DOC_VERSION = "docVersion";
    private static final String ARCHIVED_AT = "archivedAt";

    private final MongoTemplate mongo;
    private final MongoTemplate journaled;

    public void ensureIndexes() {
        Index bySite = new Index().on(SITE_ID, Direction.ASC).on(GENERATION, Direction.ASC);
        mongo.indexOps(SiteObservation.class).createIndex(bySite);
        mongo.indexOps(SitePolicy.class).createIndex(bySite);
    }

    @Override
    public Optional<SiteObservation> activeObservation(String siteId) {
        return Optional.ofNullable(mongo.findOne(active(siteId), SiteObservation.class));
    }

    @Override
    public List<ObservationSummary> activeObservations() {
        Query query = new Query(Criteria.where(ARCHIVED_AT).is(null));
        query.fields().exclude("fields").exclude("archivedFields");
        return mongo.find(query, SiteObservation.class).stream().map(ObservationSummary::from).toList();
    }

    @Override
    public boolean insert(SiteObservation observation) {
        return insert(mongo, observation);
    }

    @Override
    public boolean replace(SiteObservation previous, SiteObservation next, Durability durability) {
        ReviewStore.requireNextVersion(previous.id(), previous.docVersion(), next.id(), next.docVersion());
        return templateFor(durability).findAndReplace(atVersion(previous.id(), previous.docVersion()), next) != null;
    }

    @Override
    public Optional<SitePolicy> activePolicy(String siteId) {
        return Optional.ofNullable(mongo.findOne(active(siteId), SitePolicy.class));
    }

    @Override
    public List<SitePolicy> activePolicies() {
        return mongo.find(new Query(Criteria.where(ARCHIVED_AT).is(null)), SitePolicy.class);
    }

    @Override
    public List<PolicyVersion> policyVersions() {
        Query query = new Query();
        query.fields().exclude("fields");
        return mongo.find(query, SitePolicy.class).stream().map(PolicyVersion::from).toList();
    }

    @Override
    public boolean insert(SitePolicy policy) {
        return insert(journaled, policy);
    }

    @Override
    public boolean replace(SitePolicy previous, SitePolicy next, Durability durability) {
        ReviewStore.requireNextVersion(previous.id(), previous.docVersion(), next.id(), next.docVersion());
        return templateFor(durability).findAndReplace(atVersion(previous.id(), previous.docVersion()), next) != null;
    }

    @Override
    public long latestGeneration(String siteId) {
        return Math.max(latestGeneration(siteId, SiteObservation.class), latestGeneration(siteId, SitePolicy.class));
    }

    @Override
    public void addDaily(String day, long fields, long decided) {
        Update update = new Update().inc("fields", fields).inc("decided", decided);
        mongo.upsert(new Query(Criteria.where(ID).is(day)), update, ReviewDaily.class);
    }

    @Override
    public List<ReviewDaily> dailySince(String day) {
        Query query = new Query(Criteria.where(ID).gte(day)).with(Sort.by(Direction.ASC, ID));
        return List.copyOf(mongo.find(query, ReviewDaily.class));
    }

    private MongoTemplate templateFor(Durability durability) {
        if (durability == Durability.JOURNALED) {
            return journaled;
        }
        return mongo;
    }

    private long latestGeneration(String siteId, Class<?> type) {
        Query query = new Query(Criteria.where(SITE_ID).is(siteId))
            .with(Sort.by(Direction.DESC, GENERATION)).limit(1);
        query.fields().include(GENERATION);
        Document latest = mongo.findOne(query, Document.class, mongo.getCollectionName(type));
        if (latest == null) {
            return 0;
        }
        return latest.get(GENERATION, Number.class).longValue();
    }

    private static boolean insert(MongoTemplate template, Object document) {
        try {
            template.insert(document);
            return true;
        }
        catch (DuplicateKeyException duplicate) {
            return false;
        }
    }

    private static Query active(String siteId) {
        return new Query(Criteria.where(SITE_ID).is(siteId).and(ARCHIVED_AT).is(null));
    }

    private static Query atVersion(String id, long docVersion) {
        return new Query(Criteria.where(ID).is(id).and(DOC_VERSION).is(docVersion));
    }
}
