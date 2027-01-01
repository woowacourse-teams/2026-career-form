package com.careerform.quality.review;

import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.request;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.section;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.text;
import static com.careerform.quality.service.review.ReviewScenario.DEPARTMENT;
import static com.careerform.quality.service.review.ReviewScenario.FORM;
import static com.careerform.quality.service.review.ReviewScenario.SITE;
import static com.careerform.quality.service.review.ReviewScenario.answers;
import static com.careerform.quality.service.review.ReviewScenario.reasked;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.bson.Document;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.mongodb.core.MongoTemplate;

import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.generic.field.domain.FieldMapping;
import com.careerform.formanalysis.generic.field.domain.signature.SiteKey;
import com.careerform.quality.client.QualityDiscord.Result;
import com.careerform.quality.client.QualityDiscord.Status;
import com.careerform.quality.domain.review.ReviewDaily;
import com.careerform.quality.domain.review.SiteObservation;
import com.careerform.quality.domain.review.SitePolicy;
import com.careerform.quality.dto.request.ReviewDecisionRequest;
import com.careerform.quality.repository.review.JournaledMongoTemplate;
import com.careerform.quality.repository.review.MongoReviewStore;
import com.careerform.quality.service.review.PolicyWatch;
import com.careerform.quality.service.review.ReviewNotifier;
import com.careerform.quality.service.review.ReviewScenario;
import com.careerform.quality.service.review.WatchTurns;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;

/** 관측과 정책은 사람이 지울 때만 보관되고, 시간이 지났다는 이유로 없어지거나 바뀌지 않는다. */
@DisplayName("관측과 정책의 보관")
class ReviewRetentionTest {

    private static final String WAITING_HOST = "jobs.example.test";
    private static final String WAITING_SITE = SiteKey.of(WAITING_HOST).siteId();
    private static final String BUSY_HOST = "apply.example.test";
    private static final String BUSY_SITE = SiteKey.of(BUSY_HOST).siteId();

    private final ReviewScenario scenario = ReviewScenario.loaded();
    private final List<String> sent = new ArrayList<>();

    @AfterEach
    void stop() {
        scenario.close();
    }

    @Test
    @DisplayName("1년 전에 쌓인 관측과 그때 확인한 정책은 갱신, 기록, 감시, 알림, 다른 사이트의 삭제가 돈 뒤에도 그대로다")
    void yearOldObservationAndPolicyStay() {
        scenario.ripen();
        decide(SITE);
        ripen(WAITING_HOST);
        SiteObservation decidedObservation = scenario.store().activeObservation(SITE).orElseThrow();
        SitePolicy decidedPolicy = scenario.store().activePolicy(SITE).orElseThrow();
        SiteObservation waitingObservation = scenario.store().activeObservation(WAITING_SITE).orElseThrow();

        scenario.advance(Duration.ofDays(365));
        runEverything();

        assertThat(scenario.store().activeObservation(SITE)).contains(decidedObservation);
        assertThat(scenario.store().activePolicy(SITE)).contains(decidedPolicy);
        assertThat(scenario.copy().lookUp(FORM).decidedCandidateIds()).isNotEmpty();
        // 검토를 기다리던 사이트는 알린 표시만 더해지고 모은 것은 그대로다. 1년이 지나도 검토 대기에서 빠지지 않는다.
        SiteObservation stillWaiting = scenario.store().activeObservation(WAITING_SITE).orElseThrow();
        assertThat(stillWaiting.fields()).isEqualTo(waitingObservation.fields());
        assertThat(stillWaiting.requests()).isEqualTo(waitingObservation.requests());
        assertThat(stillWaiting.lastRequestedOn()).isEqualTo(waitingObservation.lastRequestedOn());
        assertThat(scenario.sheets().sheets().sheets()).extracting(sheet -> sheet.host()).containsExactly(WAITING_HOST);
        assertThat(sent).hasSize(1);
    }

    @Test
    @DisplayName("사람이 지운 사이트의 관측과 정책은 없어지지 않고 보관돼 남는다")
    void deletedSiteIsArchivedNotRemoved() {
        scenario.ripen();
        decide(SITE);
        SiteObservation observation = scenario.store().activeObservation(SITE).orElseThrow();
        SitePolicy policy = scenario.store().activePolicy(SITE).orElseThrow();

        scenario.deletion().delete(SITE);
        scenario.advance(Duration.ofDays(365));
        runEverything();

        assertThat(scenario.store().allObservations())
            .filteredOn(kept -> kept.siteId().equals(SITE)).singleElement().satisfies(kept -> {
                assertThat(kept.archivedAt()).isNotNull();
                assertThat(kept.fields()).isEqualTo(observation.fields());
                assertThat(kept.requests()).isEqualTo(observation.requests());
            });
        assertThat(scenario.store().allPolicies())
            .filteredOn(kept -> kept.siteId().equals(SITE)).singleElement().satisfies(kept -> {
                assertThat(kept.archivedAt()).isNotNull();
                assertThat(kept.fields()).isEqualTo(policy.fields());
            });
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "QUALITY_TEST_MONGO_URI", matches = "mongodb://127\\.0\\.0\\.1:[0-9]+")
    @DisplayName("MongoDB의 관측, 정책, 일별 집계 컬렉션에는 시간이 지나면 문서를 지우는 인덱스가 없다")
    void collectionsHaveNoExpiringIndex() {
        try (MongoClient client = MongoClients.create(System.getenv("QUALITY_TEST_MONGO_URI"))) {
            MongoTemplate template = new MongoTemplate(client,
                "cf650_test_" + UUID.randomUUID().toString().replace("-", ""));
            MongoReviewStore store = new MongoReviewStore(template, new JournaledMongoTemplate(template, 2000));
            store.ensureIndexes();
            store.insert(SiteObservation.start(SITE, ReviewScenario.HOST, 1));
            store.addDaily("2030-01-03", 1, 0);

            List<Document> indexes = new ArrayList<>();
            for (Class<?> type : List.of(SiteObservation.class, SitePolicy.class, ReviewDaily.class)) {
                template.getCollection(template.getCollectionName(type)).listIndexes().into(indexes);
            }

            assertThat(indexes).isNotEmpty().noneMatch(index -> index.containsKey("expireAfterSeconds"));
            template.getDb().drop();
        }
    }

    /** 한 해 뒤 하루 동안 도는 일을 한 번씩 돌린다: 갱신, 다른 사이트의 기록과 확인, 감시, 알림, 삭제. */
    private void runEverything() {
        scenario.copy().refresh();
        ripen(BUSY_HOST);
        decide(BUSY_SITE);
        Map<String, FieldMapping> differs = Map.of("company", new FieldMapping(DEPARTMENT, 0.9, true, null));
        for (int turn = 0; turn < 2; turn++) {
            new PolicyWatch(scenario.store(), scenario.copy(), new WatchTurns()).watch(answers(form(BUSY_HOST))
                .decisions(scenario.siteDecisions(form(BUSY_HOST))).reask(() -> reasked(differs)).build());
        }
        new ReviewNotifier(scenario.store(), scenario.copy(), scenario.sheets(), Optional.of(message -> {
            sent.add(message);
            return Result.of(Status.SENT, "123456789");
        }), "https://quality.example.test/quality/").notifyWaiting();
        scenario.deletion().delete(BUSY_SITE);
        scenario.copy().refresh();
    }

    /** 다른 host의 표준 양식 요청 3건을 이틀에 걸쳐 쌓아 검토 대기로 만든다. */
    private void ripen(String host) {
        scenario.observe(answers(form(host)).build());
        scenario.observe(answers(form(host)).build());
        scenario.nextDay();
        scenario.observe(answers(form(host)).build());
    }

    private static GenericFieldsRequest form(String host) {
        return request(host, "/apply",
            section("career", "경력", "CAREER", text("company", "회사명"), text("department", "부서"),
                text("unnamed", "직무"), text("position", "직위")),
            section("personal", "이름", "PERSONAL", text("name", "성명"), text("birth", "생년월일")));
    }

    private void decide(String siteId) {
        String revision = scenario.sheets().sheet(siteId).revision();
        scenario.decisions().decide(siteId, new ReviewDecisionRequest(revision, List.of()));
    }
}
