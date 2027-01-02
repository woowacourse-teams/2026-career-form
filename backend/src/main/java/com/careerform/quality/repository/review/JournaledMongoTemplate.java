package com.careerform.quality.repository.review;

import java.util.concurrent.TimeUnit;

import org.springframework.data.mongodb.core.MongoTemplate;

import com.mongodb.WriteConcern;
import com.mongodb.client.MongoDatabase;

/** 모든 쓰기가 저널 기록을 기다리는 MongoDB 접근. 사람의 결정을 잃지 않으려고 확인과 삭제에 쓴다. */
public class JournaledMongoTemplate extends MongoTemplate {

    private final long timeoutMs;

    public JournaledMongoTemplate(MongoTemplate original, long timeoutMs) {
        super(original.getMongoDatabaseFactory(), original.getConverter());
        if (timeoutMs < 1) {
            throw new IllegalArgumentException("제한 시간은 1ms 이상이어야 합니다");
        }
        this.timeoutMs = timeoutMs;
    }

    @Override
    protected MongoDatabase doGetDatabase() {
        return super.doGetDatabase()
            .withTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .withWriteConcern(WriteConcern.JOURNALED);
    }
}
