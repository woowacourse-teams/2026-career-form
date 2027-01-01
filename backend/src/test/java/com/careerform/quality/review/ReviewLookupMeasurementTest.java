package com.careerform.quality.review;

import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.request;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.section;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.text;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import com.careerform.evaluation.domain.CallKind;
import com.careerform.evaluation.service.DatasetLoader;
import com.careerform.formanalysis.common.domain.FieldInteractionPolicy;
import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.generic.GenericFieldsJevHttp;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.FieldCandidate;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Section;
import com.careerform.formanalysis.generic.field.application.service.GenericFieldsService;
import com.careerform.formanalysis.generic.field.domain.signature.SiteKey;
import com.careerform.formanalysis.generic.field.domain.sitepolicy.Decision;
import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider;
import com.careerform.formanalysis.policy.application.routing.TestRouters;
import com.careerform.quality.domain.review.PolicyField;
import com.careerform.quality.domain.review.ReviewAnswer;
import com.careerform.quality.domain.review.SitePolicy;
import com.careerform.quality.service.review.Exchanges;
import com.careerform.quality.service.review.ReviewScenario;

/**
 * 칸 서명 계산과 정책 조회가 칸 매칭 응답에 더하는 시간, 그리고 모든 칸을 정책이 정한 요청의 처리 시간을 잰다.
 * REVIEW_MEASURE=1일 때만 돌고 값은 PR에 적는다. 목표는 비기능 요구사항의 p99 10ms와 50ms다.
 */
@EnabledIfEnvironmentVariable(named = "REVIEW_MEASURE", matches = "1")
@DisplayName("칸 서명 계산과 정책 조회가 칸 매칭에 더하는 시간 측정")
class ReviewLookupMeasurementTest {

    private static final int WARM_UP = 300;
    private static final int RUNS = 1_000;
    private static final double LOOKUP_P99_MS = 10;
    private static final double POLICY_ONLY_P99_MS = 50;
    private static final int WIDE_SECTIONS = 30;
    private static final List<String> LABELS = List.of("회사명", "부서", "직위", "입사일", "퇴사일", "담당 업무", "고용 형태",
        "재직 상태", "퇴사 사유", "연봉");
    private static final ReviewAnswer COMPANY = ReviewAnswer.of(ReviewScenario.COMPANY, null, null);

    private final ReviewScenario scenario = ReviewScenario.loaded();
    private final StubAnalyzer analyzer = new StubAnalyzer();
    private final GenericFieldsService service = new GenericFieldsService(Optional.of(analyzer),
        TestRouters.router((host, path) -> new CompanyFormPolicyProvider.NotRegistered()),
        new FieldInteractionPolicy(), new ProfileFields(), Optional.of(scenario.copy()),
        Optional.of(scenario.recorder()));

    @AfterEach
    void stop() {
        scenario.close();
    }

    @Test
    @DisplayName("칸 300개 요청의 서명 계산과 정책 조회는 p99 10ms 안에 끝난다")
    void looksUpThreeHundredFields() {
        GenericFieldsRequest wide = wide();
        decideEverything(wide);

        Timings lookup = Timings.measure("lookup fields=300", WARM_UP, RUNS, () -> scenario.copy().lookUp(wide))
            .printed();

        assertThat(scenario.copy().lookUp(wide).decidedCandidateIds()).hasSize(300);
        assertThat(lookup.p99()).isLessThanOrEqualTo(LOOKUP_P99_MS);
    }

    @Test
    @DisplayName("평가 데이터 화면 넷의 서명 계산과 정책 조회는 p99 10ms 안에 끝난다")
    void looksUpDatasetScreens() {
        List<GenericFieldsRequest> screens = datasetScreens();
        assertThat(screens).hasSize(4);
        for (GenericFieldsRequest screen : screens) {
            decideEverything(screen);

            Timings lookup = Timings.measure("lookup dataset fields=" + fieldsOf(screen), WARM_UP, RUNS,
                () -> scenario.copy().lookUp(screen)).printed();

            assertThat(lookup.p99()).isLessThanOrEqualTo(LOOKUP_P99_MS);
        }
    }

    @Test
    @DisplayName("모든 칸을 정책이 정한 칸 300개 요청은 AI를 부르지 않고 p99 50ms 안에 답한다")
    void answersThreeHundredFieldsByPolicyOnly() {
        GenericFieldsRequest wide = wide();
        decideEverything(wide);

        Timings answer = Timings.measure("policy-only fields=300", WARM_UP, RUNS, () -> service.analyze(wide))
            .printed();

        assertThat(analyzer.partialRequests()).isNotEmpty().allMatch(Set::isEmpty);
        assertThat(answer.p99()).isLessThanOrEqualTo(POLICY_ONLY_P99_MS);
    }

    @Test
    @DisplayName("모든 칸을 정책이 정한 평가 데이터 화면은 p99 50ms 안에 답한다")
    void answersDatasetScreensByPolicyOnly() {
        for (GenericFieldsRequest screen : datasetScreens()) {
            decideEverything(screen);

            Timings answer = Timings.measure("policy-only dataset fields=" + fieldsOf(screen), WARM_UP, RUNS,
                () -> service.analyze(screen)).printed();

            assertThat(answer.p99()).isLessThanOrEqualTo(POLICY_ONLY_P99_MS);
        }
    }

    /** 요청의 모든 칸 서명에 통과 결정을 준 정책을 넣고 사본에 올린다. */
    private void decideEverything(GenericFieldsRequest request) {
        SiteKey site = SiteKey.from(request.site());
        if (scenario.store().activePolicy(site.siteId()).isPresent()) {
            return;
        }
        List<PolicyField> fields = Exchanges.SIGNATURES.of(request).values().stream().distinct()
            .map(signature -> PolicyField.decided(signature, Decision.APPROVED, "company name", "career", "CAREER",
                "TEXT", COMPANY, 0.9, COMPANY))
            .toList();
        assertThat(scenario.store().insert(SitePolicy.decide(site.siteId(), site.host(), 1, "2030-01-03", fields)))
            .isTrue();
        scenario.copy().refresh();
    }

    /** 섹션 30개에 칸 10개씩, 모두 300개인 요청. 비기능 요구사항이 잡은 요청 하나의 상한이다. */
    private static GenericFieldsRequest wide() {
        List<Section> sections = new ArrayList<>();
        for (int index = 0; index < WIDE_SECTIONS; index++) {
            int sectionIndex = index;
            FieldCandidate[] fields = LABELS.stream()
                .map(label -> text("field-" + sectionIndex + "-" + LABELS.indexOf(label), label))
                .toArray(FieldCandidate[]::new);
            sections.add(section("career-" + index, "경력 " + (index + 1), "CAREER", fields));
        }
        return request("wide.example.test", "/apply", sections.toArray(Section[]::new));
    }

    /** 평가 데이터 generic-matching v6의 칸 매칭 요청 넷. */
    private static List<GenericFieldsRequest> datasetScreens() {
        DatasetLoader loader = new DatasetLoader(
            DatasetLoader.classpath(ReviewLookupMeasurementTest.class.getClassLoader()));
        return loader.load("generic-matching", 6).cases().stream()
            .flatMap(evaluationCase -> evaluationCase.calls().stream())
            .filter(call -> call.kind() == CallKind.GENERIC_FIELDS)
            .map(call -> GenericFieldsJevHttp.JSON.treeToValue(call.request(), GenericFieldsRequest.class))
            .toList();
    }

    private static int fieldsOf(GenericFieldsRequest request) {
        return request.fieldCandidateIdsInTraversalOrder().size();
    }
}
