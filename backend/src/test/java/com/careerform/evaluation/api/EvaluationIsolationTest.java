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
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Site;
import com.careerform.formanalysis.generic.field.api.dto.response.GenericFieldsResponse;
import com.careerform.formanalysis.generic.field.application.service.GenericFieldsService;
import com.careerform.formanalysis.generic.field.domain.signature.SiteKey;
import com.careerform.formanalysis.generic.field.domain.sitepolicy.Decision;
import com.careerform.formanalysis.policy.infrastructure.mongo.FormAnalysisCompanyMongoRepository;
import com.careerform.quality.domain.review.PolicyField;
import com.careerform.quality.domain.review.ReviewAnswer;
import com.careerform.quality.domain.review.ReviewDaily;
import com.careerform.quality.domain.review.SiteObservation;
import com.careerform.quality.domain.review.SitePolicy;
import com.careerform.quality.repository.review.InMemoryReviewStore;
import com.careerform.quality.repository.review.ReviewStore;
import com.careerform.quality.service.review.PolicyCopy;
import com.careerform.quality.service.review.PolicyWatch;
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

    private static final String POLICY_HOST = "policy.example.test";
    private static final String COMPANY = "careers.career.companyName";
    private static final String DATASET_CASE =
        "evaluation/datasets/generic-matching/v4/cases/nhn-presales-initial-synthetic-01.json";

    @Autowired private JsonMapper mapper;
    @Autowired private Validator validator;
    @Autowired private ProductParts parts;
    @Autowired private GenericFieldsService productService;
    @Autowired private ReviewStore store;
    @Autowired private RecorderQueue queue;
    @Autowired private PolicyCopy copy;
    @Autowired private PolicyWatch watch;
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
        assertThat(copy.loaded()).isTrue();
        RecorderQueues.drain(queue);
        List<ReviewDaily> before = store.dailySince("2000-01-01");

        JsonNode evaluated = evaluate(request);

        assertThat(evaluated.path("fields")).isNotEmpty();
        RecorderQueues.drain(queue);
        assertThat(store.activeObservation(siteId)).isEmpty();
        assertThat(store.dailySince("2000-01-01")).isEqualTo(before);

        productService.analyze(mapper.treeToValue(request, GenericFieldsRequest.class));

        await().atMost(Duration.ofSeconds(3)).untilAsserted(() ->
            assertThat(store.activeObservation(siteId).map(SiteObservation::requests)).contains(1L));
    }

    @Test
    @DisplayName("사이트에 정책이 있어도 평가 실행은 정책을 보지 않고 감시도 돌지 않으며 제품 요청만 정책으로 답한다")
    void evaluationCallsIgnorePolicies() throws Exception {
        GenericFieldsRequest dataset = mapper.treeToValue(fieldsRequest(), GenericFieldsRequest.class);
        GenericFieldsRequest request = new GenericFieldsRequest(dataset.schemaVersion(), dataset.snapshotId(),
            new Site(POLICY_HOST, dataset.site().pathPattern()), dataset.sections(),
            dataset.supportedWriteCommands());
        String candidateId = request.fieldCandidateIdsInTraversalOrder().getFirst();
        ReviewAnswer answer = ReviewAnswer.of(COMPANY, null, null);
        SiteKey site = SiteKey.of(POLICY_HOST);
        store.insert(SitePolicy.decide(site.siteId(), site.host(), 1, "2030-01-03", List.of(
            PolicyField.decided(copy.lookUp(request).signatures().get(candidateId), Decision.APPROVED, "회사명", "경력",
                "CAREER", "TEXT", answer, 0.9, answer))));
        copy.refresh();

        JsonNode evaluated = evaluate(mapper.valueToTree(request));
        RecorderQueues.drain(queue);
        long watchCallsAfterEvaluation = watch.calls();
        GenericFieldsResponse product = productService.analyze(request);

        assertThat(evaluated.path("fields").get(0).path("candidateId").asString()).isEqualTo(candidateId);
        assertThat(evaluated.path("fields").get(0).path("profileFieldKey").isNull()).isTrue();
        assertThat(product.fields().getFirst().profileFieldKey()).isEqualTo(COMPANY);
        assertThat(product.fields().getFirst().confidence()).isEqualTo(1.0);
        // 평가 실행은 감시 차례를 타지 않는다. 탔다면 정책이 칸을 정한 첫 요청이라 가짜 모델에 다시 물은 호출이 세어진다.
        assertThat(watchCallsAfterEvaluation).isZero();
    }

    /** 평가 실행이 쓰는 길로 칸 매칭을 부른다. 모델은 모든 질문에 답하지 않는다. */
    private JsonNode evaluate(JsonNode request) {
        ServiceProductCallGateway gateway = new ServiceProductCallGateway(mapper, validator,
            new EvaluationProviders(List.of(new Provider("fake", List.of("fake-1"), Map.of(), List.of(),
                model -> new Abstaining()))), parts);
        return gateway.call(CallKind.GENERIC_FIELDS, request,
            new CallTarget("fake", "fake-1", Map.of("field-batch-size", "128", "section-concurrency", "3")));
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
