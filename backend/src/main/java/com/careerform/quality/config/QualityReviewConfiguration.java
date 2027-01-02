package com.careerform.quality.config;

import java.time.Clock;
import java.util.List;
import java.util.Optional;

import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.data.mongodb.core.MongoTemplate;

import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.common.domain.SectionCategories;
import com.careerform.formanalysis.generic.field.application.port.FieldPolicies;
import com.careerform.formanalysis.generic.field.domain.signature.FieldSignatures;
import com.careerform.monitoring.mongo.MongoMetrics;
import com.careerform.monitoring.mongo.MongoOperationObservation;
import com.careerform.quality.client.QualityDiscord;
import com.careerform.quality.client.QualityDiscord.Sender;
import com.careerform.quality.domain.review.ExampleValues;
import com.careerform.quality.repository.QualityMongoTemplate;
import com.careerform.quality.repository.review.JournaledMongoTemplate;
import com.careerform.quality.repository.review.MongoReviewStore;
import com.careerform.quality.repository.review.ReviewStore;
import com.careerform.quality.service.QualityAsyncService;
import com.careerform.quality.service.review.ExecutionLedger;
import com.careerform.quality.service.review.ExecutionReports;
import com.careerform.quality.service.review.ObservationRecorder;
import com.careerform.quality.service.review.PolicyCopy;
import com.careerform.quality.service.review.PolicyWatch;
import com.careerform.quality.service.review.RecorderQueue;
import com.careerform.quality.service.review.ReviewDecisions;
import com.careerform.quality.service.review.ReviewMetrics;
import com.careerform.quality.service.review.ReviewNotifier;
import com.careerform.quality.service.review.ReviewSchedule;
import com.careerform.quality.service.review.ReviewSheets;
import com.careerform.quality.service.review.SiteDeletion;
import com.careerform.quality.service.review.WatchTurns;

import io.micrometer.core.instrument.MeterRegistry;

/** 사람이 검토해 통과시킨 정책을 쓰는 흐름의 조립. quality가 켜진 환경에서만 뜬다. */
@Configuration
@ConditionalOnProperty(prefix = "career-form.quality", name = "enabled", havingValue = "true")
public class QualityReviewConfiguration {

    /** 관측 기록이 기다릴 수 있는 수. 이보다 밀리면 새 기록을 버려 요청 스레드와 메모리를 지킨다. */
    private static final int RECORDER_QUEUE_CAPACITY = 100;

    @Bean
    public MongoReviewStore reviewStore(
        MongoTemplate mongo,
        MeterRegistry meters,
        @Value("${management.metrics.tags.env:local}") String environment,
        @Value("${career-form.quality.db-timeout-ms:2000}") long timeoutMs
    ) {
        MongoOperationObservation observation = new MongoOperationObservation(new MongoMetrics(meters), environment);
        MongoTemplate bounded = (MongoTemplate) observation.proxy(new QualityMongoTemplate(mongo, timeoutMs));
        MongoTemplate journaled = (MongoTemplate) observation.proxy(new JournaledMongoTemplate(mongo, timeoutMs));
        return new MongoReviewStore(bounded, journaled);
    }

    @Bean
    public PolicyCopy policyCopy(
        ReviewStore store,
        SectionCategories categories,
        ProfileFields profileFields,
        @Value("${career-form.quality.review.no-policy-hosts:}") List<String> noPolicyHosts
    ) {
        return new PolicyCopy(store, new FieldSignatures(categories), profileFields, noPolicyHosts);
    }

    @Bean(destroyMethod = "close")
    public RecorderQueue reviewRecorderQueue() {
        return new RecorderQueue(RECORDER_QUEUE_CAPACITY);
    }

    @Bean
    public PolicyWatch policyWatch(ReviewStore store, PolicyCopy copy) {
        return new PolicyWatch(store, copy, new WatchTurns());
    }

    @Bean
    public ExecutionLedger executionLedger(ReviewStore store, RecorderQueue queue) {
        return new ExecutionLedger(store, queue, Clock.systemUTC());
    }

    @Bean
    public ExecutionReports executionReports(QualityAsyncService qualityAsyncService, ExecutionLedger ledger) {
        return new ExecutionReports(qualityAsyncService, ledger);
    }

    @Bean
    public ObservationRecorder observationRecorder(
        ReviewStore store,
        RecorderQueue queue,
        PolicyWatch watch,
        ExecutionLedger ledger,
        SectionCategories categories
    ) {
        return new ObservationRecorder(store, queue, Clock.systemUTC(), watch, ledger, categories);
    }

    @Bean
    public ReviewMetrics reviewMetrics(
        MeterRegistry meters,
        PolicyCopy copy,
        RecorderQueue queue,
        ObservationRecorder recorder,
        PolicyWatch watch
    ) {
        return new ReviewMetrics(meters, copy, queue, recorder, watch);
    }

    /** 칸 매칭이 읽는 정책. 정책 사본을 그대로 읽되 서명 계산과 조회에 걸린 시간을 잰다. */
    @Bean
    @Primary
    public FieldPolicies timedFieldPolicies(PolicyCopy copy, ReviewMetrics metrics) {
        return metrics.timed(copy);
    }

    @Bean
    public ReviewSheets reviewSheets(ReviewStore store, PolicyCopy copy) {
        return new ReviewSheets(store, copy, ExampleValues.load(), Clock.systemUTC());
    }

    @Bean
    public ReviewDecisions reviewDecisions(ReviewStore store, PolicyCopy copy, ReviewSheets sheets) {
        return new ReviewDecisions(store, copy, sheets, Clock.systemUTC());
    }

    @Bean
    public SiteDeletion siteDeletion(ReviewStore store, PolicyCopy copy) {
        return new SiteDeletion(store, copy, Clock.systemUTC());
    }

    /** Discord로 보낼 수 없는 환경에서는 전송기 없이 만들어 알림만 건너뛴다. */
    @Bean
    public ReviewNotifier reviewNotifier(
        ReviewStore store,
        PolicyCopy copy,
        ReviewSheets sheets,
        QualityDiscordSwitch discord,
        @Value("${career-form.quality.discord.webhook:}") String webhook,
        @Value("${career-form.quality.management-url:}") String managementUrl
    ) {
        Optional<Sender> sender = discord.usable() ? Optional.of(new QualityDiscord(webhook)::send) : Optional.empty();
        return new ReviewNotifier(store, copy, sheets, sender, managementUrl);
    }

    @Bean
    public ReviewSchedule reviewSchedule(PolicyCopy copy, ReviewNotifier notifier) {
        return new ReviewSchedule(copy, notifier);
    }

    /** 시작할 때 인덱스를 확인하고 정책을 한 번 올린다. 저장소를 쓸 수 없어도 서버는 뜬다. */
    @Bean
    public ApplicationRunner reviewStartup(MongoReviewStore store, ReviewSchedule schedule) {
        return arguments -> {
            try {
                store.ensureIndexes();
            }
            catch (RuntimeException exception) {
                LoggerFactory.getLogger(QualityReviewConfiguration.class).warn("REVIEW_INDEXES_UNAVAILABLE");
            }
            schedule.refreshPolicies();
        };
    }
}
