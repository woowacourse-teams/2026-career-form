package com.careerform.quality.review;

import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.request;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.section;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.text;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.IntStream;

import org.bson.RawBsonDocument;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.mongodb.core.MongoTemplate;

import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.FieldCandidate;
import com.careerform.formanalysis.generic.field.application.port.Exchange;
import com.careerform.formanalysis.generic.field.domain.signature.SiteKey;
import com.careerform.formanalysis.generic.field.domain.sitepolicy.Decision;
import com.careerform.quality.domain.review.AnswerCount;
import com.careerform.quality.domain.review.ExampleValues;
import com.careerform.quality.domain.review.ObservedField;
import com.careerform.quality.domain.review.PolicyField;
import com.careerform.quality.domain.review.ReviewAnswer;
import com.careerform.quality.domain.review.SiteObservation;
import com.careerform.quality.domain.review.SitePolicy;
import com.careerform.quality.dto.request.ReviewDecisionRequest;
import com.careerform.quality.repository.review.JournaledMongoTemplate;
import com.careerform.quality.repository.review.MongoReviewStore;
import com.careerform.quality.repository.review.ReviewStore.Durability;
import com.careerform.quality.service.review.Exchanges;
import com.careerform.quality.service.review.ObservationFold;
import com.careerform.quality.service.review.PolicyCopy;
import com.careerform.quality.service.review.ReviewDecisions;
import com.careerform.quality.service.review.ReviewSheets;
import com.careerform.quality.service.review.SiteDeletion;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.model.Filters;

/**
 * 관측이 많이 쌓인 MongoDB에서 검토 조회, 확인, 삭제에 걸리는 시간과 관측 문서 크기를 잰다.
 * 칸 1,000개인 사이트 1곳, 조건을 채운 사이트 1,000곳(그 가운데 검토 대기 100곳), 그 밖의 작은 사이트 25,000곳을 넣는다.
 * REVIEW_MEASURE=1이고 로컬 MongoDB가 있을 때만 돌고 값은 PR에 적는다. 로그인 확인 시간은 재지 않는다.
 */
@EnabledIfEnvironmentVariable(named = "REVIEW_MEASURE", matches = "1")
@EnabledIfEnvironmentVariable(named = "QUALITY_TEST_MONGO_URI", matches = "mongodb://127\\.0\\.0\\.1:[0-9]+")
@TestMethodOrder(OrderAnnotation.class)
@DisplayName("검토 조회, 확인, 삭제 시간과 관측 문서 크기 측정")
class ReviewQueryMeasurementTest {

    private static final int SMALL_SITES = 25_000;
    private static final int RIPE_SITES = 1_000;
    private static final int WAITING_SITES = 100;
    private static final int SMALL_FIELDS = 10;
    private static final int BIG_FIELDS = SiteObservation.MAX_FIELDS;
    private static final int BATCH = 1_000;
    private static final int QUERY_RUNS = 200;
    private static final int QUERY_WARM_UP = 20;
    private static final double QUERY_P99_MS = 500;
    private static final double WRITE_P99_MS = 1_000;
    private static final int DOCUMENT_LIMIT_BYTES = 500 * 1024;
    private static final String BIG_HOST = "big.example.test";
    private static final String BIG_SITE = SiteKey.of(BIG_HOST).siteId();
    private static final String TODAY = "2030-01-03";
    private static final String YESTERDAY = "2030-01-02";
    private static final ReviewAnswer COMPANY = ReviewAnswer.of("careers.career.companyName", null, null);
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2030-01-03T03:00:00Z"), ZoneOffset.UTC);

    private static MongoClient client;
    private static MongoTemplate template;
    private static MongoReviewStore store;
    private static PolicyCopy copy;
    private static ReviewSheets sheets;

    @BeforeAll
    static void seed() {
        client = MongoClients.create(System.getenv("QUALITY_TEST_MONGO_URI"));
        template = new MongoTemplate(client, "cf650_measure_" + UUID.randomUUID().toString().replace("-", ""));
        store = new MongoReviewStore(template, new JournaledMongoTemplate(template, 2000));
        store.ensureIndexes();
        insertObservations();
        copy = new PolicyCopy(store, Exchanges.SIGNATURES, Exchanges.PROFILE_FIELDS, List.of());
        Timings.measure("copy refresh policies=" + (RIPE_SITES - WAITING_SITES), 0, 1, copy::refresh).printed();
        sheets = new ReviewSheets(store, copy, ExampleValues.load(), CLOCK);
    }

    @AfterAll
    static void dropDatabase() {
        template.getDb().drop();
        client.close();
    }

    @Test
    @Order(1)
    @DisplayName("검토 목록, 수치 세 개, 정책 목록 조회는 p99 500ms 안에 끝난다")
    void listsWithinHalfASecond() {
        assertThat(sheets.sheets().sheets()).hasSize(WAITING_SITES + 1);
        assertThat(sheets.policies().policies()).hasSize(RIPE_SITES - WAITING_SITES);

        Timings waiting = Timings.measure("waiting list", QUERY_WARM_UP, QUERY_RUNS, sheets::sheets).printed();
        Timings summary = Timings.measure("summary", QUERY_WARM_UP, QUERY_RUNS, sheets::summary).printed();
        Timings policies = Timings.measure("policy list", QUERY_WARM_UP, QUERY_RUNS, sheets::policies).printed();

        assertThat(List.of(waiting.p99(), summary.p99(), policies.p99()))
            .allSatisfy(p99 -> assertThat(p99).isLessThanOrEqualTo(QUERY_P99_MS));
    }

    @Test
    @Order(2)
    @DisplayName("칸이 1,000개인 사이트의 한 장 조회는 p99 500ms 안에 끝난다")
    void opensTheBiggestSheetWithinHalfASecond() {
        assertThat(sheets.sheet(BIG_SITE).sections().stream().mapToInt(section -> section.fields().size()).sum())
            .isEqualTo(BIG_FIELDS);

        Timings sheet = Timings.measure("sheet fields=" + BIG_FIELDS, QUERY_WARM_UP, QUERY_RUNS,
            () -> sheets.sheet(BIG_SITE)).printed();

        assertThat(sheet.p99()).isLessThanOrEqualTo(QUERY_P99_MS);
    }

    @Test
    @Order(3)
    @DisplayName("칸이 1,000개인 사이트에 새 칸이 든 요청을 더해도 칸은 1,000개이고 문서는 500KB를 넘지 않는다")
    void biggestObservationStaysUnderTheLimit() {
        FieldCandidate[] unseen = IntStream.range(0, 50)
            .mapToObj(index -> text("new-" + index, "회사명")).toArray(FieldCandidate[]::new);
        Exchanges answered = Exchanges.of(request(BIG_HOST, "/apply", section("new", "새 섹션", "CAREER", unseen)));
        IntStream.range(0, 50).forEach(index -> answered.answered("new-" + index, COMPANY.key(), 0.9));
        Exchange exchange = answered.complete("new").build();
        SiteObservation before = store.activeObservation(BIG_SITE).orElseThrow();

        SiteObservation after = before.observed(TODAY, ObservationFold.sightings(exchange, Exchanges.CATEGORIES));
        assertThat(store.replace(before, after, Durability.ACKNOWLEDGED)).isTrue();

        int bytes = template.getCollection(template.getCollectionName(SiteObservation.class))
            .find(Filters.eq("_id", after.id()), RawBsonDocument.class).first().getByteBuffer().remaining();
        System.out.println(String.format(Locale.ROOT, "REVIEW_MEASURE observation document fields=%d bytes=%d",
            after.fields().size(), bytes));
        assertThat(after.requests()).isEqualTo(before.requests() + 1);
        assertThat(after.fields()).hasSize(BIG_FIELDS);
        assertThat(bytes).isLessThanOrEqualTo(DOCUMENT_LIMIT_BYTES);
    }

    @Test
    @Order(4)
    @DisplayName("확인과 삭제는 p99 1초 안에 끝난다")
    void decidesAndDeletesWithinASecond() {
        ReviewDecisions decisions = new ReviewDecisions(store, copy, sheets, CLOCK);
        SiteDeletion deletion = new SiteDeletion(store, copy, CLOCK);
        List<String> waiting = new ArrayList<>(IntStream.range(0, WAITING_SITES).mapToObj(index -> siteId(index))
            .toList());
        waiting.add(BIG_SITE);
        long[] decideNanos = new long[waiting.size()];
        long[] deleteNanos = new long[waiting.size()];

        for (int index = 0; index < waiting.size(); index++) {
            String siteId = waiting.get(index);
            ReviewDecisionRequest request = new ReviewDecisionRequest(sheets.sheet(siteId).revision(), List.of());
            long startedAt = System.nanoTime();
            decisions.decide(siteId, request);
            decideNanos[index] = System.nanoTime() - startedAt;
        }
        for (int index = 0; index < waiting.size(); index++) {
            long startedAt = System.nanoTime();
            deletion.delete(waiting.get(index));
            deleteNanos[index] = System.nanoTime() - startedAt;
        }

        Timings decide = Timings.of("decide", decideNanos).printed();
        Timings delete = Timings.of("delete", deleteNanos).printed();
        assertThat(sheets.sheets().sheets()).isEmpty();
        assertThat(decide.p99()).isLessThanOrEqualTo(WRITE_P99_MS);
        assertThat(delete.p99()).isLessThanOrEqualTo(WRITE_P99_MS);
    }

    /** 조건을 채운 사이트 1,000곳(앞의 100곳은 검토 대기, 나머지는 정책이 모두 정함), 작은 사이트 25,000곳, 큰 사이트 1곳. */
    private static void insertObservations() {
        List<SiteObservation> observations = new ArrayList<>();
        List<SitePolicy> policies = new ArrayList<>();
        for (int index = 0; index < RIPE_SITES; index++) {
            observations.add(ripe(host(index), index, SMALL_FIELDS));
            if (index >= WAITING_SITES) {
                policies.add(policy(host(index), index));
            }
        }
        for (int index = RIPE_SITES; index < RIPE_SITES + SMALL_SITES; index++) {
            String siteId = siteId(index);
            observations.add(new SiteObservation(SiteObservation.idOf(siteId, 1), siteId, host(index), 1, 0, null, 1,
                1, TODAY, fields(index, SMALL_FIELDS, 1), List.of(), null, List.of()));
        }
        observations.add(ripe(BIG_HOST, RIPE_SITES + SMALL_SITES, BIG_FIELDS));
        for (int from = 0; from < observations.size(); from += BATCH) {
            template.insert(observations.subList(from, Math.min(from + BATCH, observations.size())),
                SiteObservation.class);
        }
        template.insert(policies, SitePolicy.class);
    }

    /** 요청 3건이 이틀에 걸쳐 왔고 모든 칸이 후보인 사이트. */
    private static SiteObservation ripe(String host, int siteIndex, int fieldCount) {
        String siteId = SiteKey.of(host).siteId();
        List<ObservedField> fields = fields(siteIndex, fieldCount, 3);
        return new SiteObservation(SiteObservation.idOf(siteId, 1), siteId, host, 1, 0, null, 3, 2, YESTERDAY, fields,
            fields.stream().map(ObservedField::signature).toList(), null, List.of());
    }

    private static List<ObservedField> fields(int siteIndex, int count, long seen) {
        return IntStream.range(0, count)
            .mapToObj(index -> new ObservedField(signature(siteIndex, index), "company name number " + index,
                "career history section " + (index / 20), "CAREER", "TEXT", seen, 0.9,
                List.of(AnswerCount.of(COMPANY, seen)), List.of(AnswerCount.of(COMPANY, seen))))
            .toList();
    }

    private static SitePolicy policy(String host, int siteIndex) {
        List<PolicyField> decided = IntStream.range(0, SMALL_FIELDS)
            .mapToObj(index -> PolicyField.decided(signature(siteIndex, index), Decision.APPROVED,
                "company name number " + index, "career history section 0", "CAREER", "TEXT", COMPANY, 0.9, COMPANY))
            .toList();
        return SitePolicy.decide(SiteKey.of(host).siteId(), host, 1, YESTERDAY, decided);
    }

    private static String host(int index) {
        return String.format(Locale.ROOT, "site-%05d.example.test", index);
    }

    private static String siteId(int index) {
        return SiteKey.of(host(index)).siteId();
    }

    /** 칸 서명과 같은 모양(16진수 64자)의 값. */
    private static String signature(int siteIndex, int fieldIndex) {
        return String.format(Locale.ROOT, "%032x%032x", siteIndex, fieldIndex);
    }
}
