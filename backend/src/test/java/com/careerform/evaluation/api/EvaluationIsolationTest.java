package com.careerform.evaluation.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import jakarta.validation.Validator;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.careerform.ai.model.ChoiceModel;
import com.careerform.evaluation.domain.CallKind;
import com.careerform.evaluation.domain.CallTarget;
import com.careerform.evaluation.repository.InMemoryResultStore;
import com.careerform.evaluation.repository.InMemoryRunStore;
import com.careerform.evaluation.repository.InMemoryScoringStore;
import com.careerform.evaluation.repository.ResultStore;
import com.careerform.evaluation.repository.RunStore;
import com.careerform.evaluation.repository.ScoringStore;
import com.careerform.evaluation.service.EvaluationProviders;
import com.careerform.evaluation.service.EvaluationProviders.Provider;
import com.careerform.evaluation.service.ServiceProductCallGateway;
import com.careerform.evaluation.service.ServiceProductCallGateway.ProductParts;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.generic.field.application.service.GenericFieldsService;
import com.careerform.formanalysis.generic.field.domain.signature.SiteKey;
import com.careerform.formanalysis.policy.infrastructure.mongo.FormAnalysisCompanyMongoRepository;
import com.careerform.quality.domain.review.SiteObservation;
import com.careerform.quality.repository.review.InMemoryReviewStore;
import com.careerform.quality.repository.review.ReviewStore;
import com.careerform.quality.service.review.PolicyCopy;
import com.careerform.quality.service.review.RecorderQueue;
import com.careerform.quality.service.review.RecorderQueues;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(properties = {
    "spring.mongodb.uri=mongodb://localhost/career-form-test?serverSelectionTimeoutMS=200",
    "career-form.llm.enabled=false",
    "management.health.mongodb.enabled=false",
    "career-form.evaluation.enabled=true",
    "career-form.evaluation.seed-records.enabled=false",
    "career-form.evaluation.poll-interval=1h",
    "career-form.quality.enabled=true",
    "career-form.quality.password-hash=pbkdf2-sha256$600000$cXVhbGl0eS10ZXN0LXNhbHQ="
        + "$/lpJNQ22MGBxyHPYyp6YAZCUPj5Wxy6qAUnA421bHCk="
})
@MockitoBean(name = "startupPolicySeeder", types = ApplicationRunner.class)
@MockitoBean(name = "hplaceFormPolicySeeder", types = ApplicationRunner.class)
@Import(EvaluationIsolationTest.Stores.class)
@DisplayName("평가 실행과 사이트 관측의 분리")
class EvaluationIsolationTest {

    private static final String DATASET_CASE =
        "evaluation/datasets/generic-matching/v4/cases/nhn-presales-initial-synthetic-01.json";

    @Autowired private JsonMapper mapper;
    @Autowired private Validator validator;
    @Autowired private ProductParts parts;
    @Autowired private GenericFieldsService productService;
    @Autowired private ReviewStore store;
    @Autowired private RecorderQueue queue;
    @Autowired private PolicyCopy copy;
    @MockitoBean private FormAnalysisCompanyMongoRepository companies;

    @TestConfiguration(proxyBeanMethods = false)
    static class Stores {
        @Bean @Primary RunStore memoryRunStore() { return new InMemoryRunStore(); }
        @Bean @Primary ResultStore memoryResultStore() { return new InMemoryResultStore(); }
        @Bean @Primary ScoringStore memoryScoringStore() { return new InMemoryScoringStore(); }
        @Bean @Primary ReviewStore memoryReviewStore() { return new InMemoryReviewStore(); }
    }

    @Test
    @DisplayName("같은 요청이라도 평가 실행은 관측에 쌓지 않고 제품 요청만 쌓는다")
    void evaluationCallsAreNotObserved() throws Exception {
        JsonNode request = fieldsRequest();
        String siteId = SiteKey.of(request.path("site").path("host").asString()).siteId();
        ServiceProductCallGateway gateway = new ServiceProductCallGateway(mapper, validator,
            new EvaluationProviders(List.of(new Provider("fake", List.of("fake-1"), Map.of(), List.of(),
                model -> new Abstaining()))), parts);
        assertThat(copy.loaded()).isTrue();

        JsonNode evaluated = gateway.call(CallKind.GENERIC_FIELDS, request,
            new CallTarget("fake", "fake-1", Map.of("field-batch-size", "128", "section-concurrency", "3")));

        assertThat(evaluated.path("fields")).isNotEmpty();
        RecorderQueues.drain(queue);
        assertThat(store.activeObservation(siteId)).isEmpty();
        assertThat(store.dailySince("2000-01-01")).isEmpty();

        productService.analyze(mapper.treeToValue(request, GenericFieldsRequest.class));

        await().atMost(Duration.ofSeconds(3)).untilAsserted(() ->
            assertThat(store.activeObservation(siteId).map(SiteObservation::requests)).contains(1L));
    }

    private JsonNode fieldsRequest() throws Exception {
        JsonNode file = mapper.readTree(getClass().getClassLoader().getResourceAsStream(DATASET_CASE));
        for (JsonNode call : file.path("calls")) {
            if ("GENERIC_FIELDS".equals(call.path("kind").asString())) {
                return call.path("request");
            }
        }
        throw new IllegalStateException("dataset case has no GENERIC_FIELDS call");
    }

    /** 모든 질문에 답하지 않는 가짜 모델. */
    private static final class Abstaining implements ChoiceModel {

        @Override
        public String provider() {
            return "fake";
        }

        @Override
        public String model() {
            return "fake-1";
        }

        @Override
        public Answers answer(Object state, Map<String, Question> questions) {
            Map<String, Judgement> result = new LinkedHashMap<>();
            questions.keySet().forEach(id -> result.put(id, new Judgement(ChoiceModel.ABSTAIN, 0.5, Map.of())));
            return Answers.of(provider(), result);
        }

        @Override
        public Map<String, String> choose(Object state, Map<String, Question> questions) {
            return Map.of();
        }
    }
}
