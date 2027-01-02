package com.careerform.quality.repository.review;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import org.bson.BsonBoolean;
import org.bson.BsonDocument;
import org.bson.Document;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.mongodb.core.MongoTemplate;

import com.careerform.quality.domain.review.SiteObservation;
import com.careerform.quality.domain.review.SitePolicy;
import com.careerform.quality.repository.review.ReviewStore.Durability;
import com.mongodb.ConnectionString;
import com.mongodb.MongoClientSettings;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.event.CommandListener;
import com.mongodb.event.CommandStartedEvent;

@EnabledIfEnvironmentVariable(named = "QUALITY_TEST_MONGO_URI", matches = "mongodb://127\\.0\\.0\\.1:[0-9]+")
@DisplayName("격리 MongoDB의 검토 저장소")
class MongoReviewStoreTest extends ReviewStoreContract {

    private static final Instant NOW = Instant.parse("2030-01-03T00:00:00Z");
    private static final String SITE = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
    private static final List<BsonDocument> WRITES = new CopyOnWriteArrayList<>();
    private static MongoClient client;

    private MongoTemplate template;
    private MongoReviewStore store;

    @BeforeAll
    static void connect() {
        client = MongoClients.create(MongoClientSettings.builder()
            .applyConnectionString(new ConnectionString(System.getenv("QUALITY_TEST_MONGO_URI")))
            .addCommandListener(new CommandListener() {
                @Override
                public void commandStarted(CommandStartedEvent event) {
                    if (List.of("insert", "findAndModify", "update").contains(event.getCommandName())) {
                        WRITES.add(event.getCommand().clone());
                    }
                }
            })
            .build());
    }

    @AfterAll
    static void disconnect() {
        client.close();
    }

    @BeforeEach
    void freshDatabase() {
        template = new MongoTemplate(client, "cf650_test_" + UUID.randomUUID().toString().replace("-", ""));
        store = new MongoReviewStore(template, new JournaledMongoTemplate(template, 2000));
        store.ensureIndexes();
        WRITES.clear();
    }

    @Override
    protected ReviewStore store() {
        return store;
    }

    @Test
    @DisplayName("세 컬렉션 어디에도 만료 인덱스가 없어 관측과 정책이 자동으로 지워지지 않는다")
    void noCollectionHasExpiryIndex() {
        store.insert(SiteObservation.start(SITE, "careers.example.test", 1));
        store.insert(SitePolicy.decide(SITE, "careers.example.test", 1, "2030-01-03", List.of()));
        store.addDaily("2030-01-03", 1, 0);

        List<Document> indexes = new ArrayList<>();
        for (String collection : List.of("quality_review_observations", "quality_review_policies",
            "quality_review_daily")) {
            assertThat(template.collectionExists(collection)).as(collection).isTrue();
            template.getCollection(collection).listIndexes().into(indexes);
        }

        assertThat(indexes).isNotEmpty();
        assertThat(indexes).noneMatch(index -> index.containsKey("expireAfterSeconds"));
    }

    @Test
    @DisplayName("정책을 만드는 쓰기와 저널을 기다리라고 한 쓰기는 저널 기록을 기다린다")
    void durableWritesWaitForJournal() {
        SitePolicy policy = SitePolicy.decide(SITE, "careers.example.test", 1, "2030-01-03", List.of());
        SiteObservation observation = SiteObservation.start(SITE, "careers.example.test", 1);

        store.insert(policy);
        store.replace(policy, policy.archived(NOW), Durability.JOURNALED);
        store.insert(observation);
        store.replace(observation, observation.archived(NOW), Durability.JOURNALED);

        assertThat(journaled("quality_review_policies")).containsExactly(true, true);
        assertThat(journaled("quality_review_observations")).containsExactly(false, true);
    }

    @Test
    @DisplayName("요청마다 쌓는 관측과 일별 집계의 쓰기는 저널 기록을 기다리지 않는다")
    void recorderWritesDoNotWaitForJournal() {
        SiteObservation observation = SiteObservation.start(SITE, "careers.example.test", 1);

        store.insert(observation);
        store.replace(observation, observation.archived(NOW), Durability.ACKNOWLEDGED);
        store.addDaily("2030-01-03", 1, 0);

        assertThat(journaled("quality_review_observations")).containsExactly(false, false);
        assertThat(journaled("quality_review_daily")).containsExactly(false);
    }

    private static List<Boolean> journaled(String collection) {
        return WRITES.stream()
            .filter(command -> collection.equals(command.get(command.getFirstKey()).asString().getValue()))
            .map(command -> command.containsKey("writeConcern")
                && command.getDocument("writeConcern").getBoolean("j", BsonBoolean.FALSE).getValue())
            .toList();
    }
}
