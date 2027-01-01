package com.careerform.quality.config;

import java.time.Clock;
import java.time.Duration;

import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;

import com.careerform.monitoring.mongo.MongoMetrics;
import com.careerform.monitoring.mongo.MongoOperationObservation;
import com.careerform.quality.QualityCollectionService;
import com.careerform.quality.QualityDailyBatch;
import com.careerform.quality.QualityRegistry;
import com.careerform.quality.client.QualityDiscord;
import com.careerform.quality.client.QualityDiscord.Result;
import com.careerform.quality.client.QualityDiscord.Sender;
import com.careerform.quality.client.QualityDiscord.Status;
import com.careerform.quality.repository.MongoQualitySessions;
import com.careerform.quality.repository.MongoQualityStore;
import com.careerform.quality.repository.QualityDirtySources;
import com.careerform.quality.repository.QualityMongoTemplate;
import com.careerform.quality.repository.QualityStore;
import com.careerform.quality.service.QualityAccess;
import com.careerform.quality.service.QualityAsyncService;
import com.careerform.quality.service.QualityRegistration;
import com.careerform.quality.service.QualityRepair;
import com.careerform.quality.service.QualityRollup;
import com.careerform.quality.service.QualitySchedule;
import com.careerform.quality.service.QualityStats;
import com.careerform.quality.service.QualityTaskQueue;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(prefix = "career-form.quality", name = "enabled", havingValue = "true")
public class QualityConfiguration {
    @Bean public QualityRepair qualityRepair(
        QualityStore store,
        QualityRegistry registry,
        QualityRollup rollup,
        @Value("${management.metrics.tags.env:local}") String environment,
        @Value("${career-form.quality.repair-batch-size:16}") int batchSize,
        @Value("${career-form.quality.repair-budget-ms:1000}") long budgetMs
    ) {
        return new QualityRepair(store, registry, rollup, Clock.systemUTC(), environment, batchSize, Duration.ofMillis(budgetMs));
    }

    @Bean public QualityDiscordSwitch qualityDiscordSwitch(
        @Value("${management.metrics.tags.env:local}") String environment,
        @Value("${career-form.quality.discord.enabled:false}") boolean enabled,
        @Value("${career-form.quality.discord.environment:prod}") String notificationEnvironment,
        @Value("${career-form.quality.discord.webhook:}") String webhook,
        @Value("${career-form.quality.management-url:}") String managementUrl,
        @Value("${career-form.quality.discord.daily-request-enabled:false}") boolean dailyRequestEnabled
    ) {
        return QualityDiscordSwitch.of(enabled, environment, notificationEnvironment, webhook, managementUrl,
            dailyRequestEnabled);
    }

    @Bean public QualityDailyBatch qualityBatch(
        QualityStore store,
        QualityRegistry registry,
        QualityDiscordSwitch discord,
        @Value("${management.metrics.tags.env:local}") String environment,
        @Value("${career-form.quality.discord.webhook:}") String webhook,
        @Value("${career-form.quality.management-url:}") String managementUrl,
        @Value("${career-form.quality.selection.days:7}") int days,
        @Value("${career-form.quality.selection.minimum-sample:20}") long minimumSample
    ) {
        // Discord 스위치를 켜도 09:20 필드 수 확인 요청은 따로 켜야 나간다. 검토 대기 알림은 이 값과 상관없이 나간다.
        boolean configured = discord.dailyRequest();
        Sender sender = configured
            ? new QualityDiscord(webhook)::send
            : message -> Result.of(Status.NOT_CONFIGURED, null);
        return new QualityDailyBatch(store, registry, Clock.systemUTC(), environment, managementUrl, configured, sender, days,
            minimumSample);
    }

    @Bean public QualityTaskQueue qualityTasks(
        MeterRegistry meters,
        @Value("${career-form.quality.queue-capacity:64}") int capacity,
        @Value("${career-form.quality.retained-bytes:4194304}") long bytes,
        @Value("${career-form.quality.event-bytes:131072}") long eventBytes,
        @Value("${career-form.quality.dependency-ttl-ms:30000}") long lifetime
    ) {
        return new QualityTaskQueue(capacity, bytes, eventBytes, Duration.ofMillis(lifetime), Clock.systemUTC(), meters);
    }

    @Bean public QualityDirtySources qualityDirtySources(
        MeterRegistry meters,
        @Value("${career-form.quality.aggregate-capacity:1024}") int capacity,
        @Value("${career-form.quality.aggregate-ttl-ms:86400000}") long lifetime,
        @Value("${career-form.quality.aggregate-attempts:3}") int attempts
    ) {
        return new QualityDirtySources(capacity, Duration.ofMillis(lifetime), attempts, Clock.systemUTC(), meters);
    }

    @Bean public QualityAsyncService qualityObservations(
        QualityTaskQueue tasks,
        QualityCollectionService collector,
        QualityRegistry registry,
        MeterRegistry meters,
        @Value("${career-form.quality.registration-capacity:256}") int capacity
    ) {
        return new QualityAsyncService(new QualityRegistration(capacity, Clock.systemUTC(), meters), tasks, collector, registry);
    }

    @Bean public QualitySchedule qualitySchedule(
        QualityDailyBatch batch,
        QualityRepair repair,
        QualityTaskQueue tasks,
        QualityDirtySources dirty,
        QualityStore store,
        QualityRollup rollup,
        @Value("${career-form.quality.aggregate-batch-size:64}") int batchSize
    ) {
        return new QualitySchedule(batch, repair, tasks, dirty, store, rollup, batchSize);
    }

    @Bean public MongoQualityStore qualityStore(
        MongoTemplate mongo,
        MeterRegistry meters,
        @Value("${management.metrics.tags.env:local}") String environment,
        @Value("${career-form.quality.db-timeout-ms:2000}") long timeoutMs
    ) {
        QualityMongoTemplate bounded = new QualityMongoTemplate(mongo, timeoutMs);
        Object observed = new MongoOperationObservation(
            new MongoMetrics(meters), environment).proxy(bounded);
        return new MongoQualityStore((MongoTemplate) observed);
    }

    @Bean public MongoQualitySessions qualitySessions(MongoTemplate mongo) { return new MongoQualitySessions(mongo); }

    @Bean public QualityRegistry qualityRegistry(QualityStore store, @Value("${management.metrics.tags.env:local}") String environment) {
        return new QualityRegistry(store, Clock.systemUTC(), environment);
    }

    @Bean public QualityRollup qualityRollup(QualityStore store, QualityRegistry registry) {
        return new QualityRollup(store, registry, Clock.systemUTC());
    }

    @Bean public QualityStats qualityStats(QualityStore store, @Value("${management.metrics.tags.env:local}") String environment) {
        return new QualityStats(store, Clock.systemUTC(), environment);
    }

    @Bean public QualityCollectionService qualityCollector(
        QualityStore store,
        QualityRollup rollup,
        QualityRegistry registry,
        QualityDirtySources dirty,
        @Value("${management.metrics.tags.env:local}") String environment,
        @Value("${career-form.quality.version:unknown}") String version
    ) {
        return new QualityCollectionService(store, Clock.systemUTC(), environment, version, rollup, registry, dirty);
    }

    @Bean public QualityAccess qualityAccess(
        MongoQualitySessions sessions,
        @Value("${career-form.quality.password-hash:}") String passwordHash,
        @Value("${career-form.quality.query-token-hash:}") String queryHash
    ) {
        return new QualityAccess(Clock.systemUTC(), passwordHash, queryHash, sessions);
    }

    @Bean public ApplicationRunner qualityIndexes(MongoQualityStore store, MongoQualitySessions sessions) {
        return arguments -> {
            try {
                store.ensureIndexes();
                sessions.ensureIndexes();
            } catch (RuntimeException exception) {
                LoggerFactory.getLogger(QualityConfiguration.class).warn("QUALITY_INDEXES_UNAVAILABLE");
            }
        };
    }
}
