package com.careerform.quality.service.review;

import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.request;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.section;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.text;
import static com.careerform.quality.service.review.ReviewScenario.COMPANY;
import static com.careerform.quality.service.review.ReviewScenario.DEPARTMENT;
import static com.careerform.quality.service.review.ReviewScenario.HOST;
import static com.careerform.quality.service.review.ReviewScenario.SIGNATURE;
import static com.careerform.quality.service.review.ReviewScenario.SITE;
import static com.careerform.quality.service.review.ReviewScenario.answers;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;

import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.generic.field.domain.sitepolicy.Decision;
import com.careerform.quality.domain.review.PolicyField;
import com.careerform.quality.domain.review.ReviewAnswer;
import com.careerform.quality.domain.review.ReviewCause;
import com.careerform.quality.domain.review.SitePolicy;
import com.careerform.quality.dto.request.ReviewDecisionRequest;
import com.careerform.quality.dto.response.ReviewDecisionResponse;
import com.careerform.quality.dto.response.ReviewPoliciesResponse.Policy;
import com.careerform.quality.dto.response.ReviewSheetResponse;
import com.careerform.quality.dto.response.ReviewSheetResponse.Review;
import com.careerform.quality.dto.response.ReviewSheetResponse.Row;
import com.careerform.quality.dto.response.ReviewSheetsResponse.Sheet;
import com.careerform.quality.exception.ReviewException;
import com.careerform.quality.exception.ReviewException.Reason;
import com.careerform.quality.repository.review.ReviewStore.Durability;

@DisplayName("검토 장의 확인")
class ReviewDecisionsTest {

    private static final GenericFieldsRequest WIDER = request(
        section("career", "경력", "CAREER", text("company", "회사명"), text("department", "부서"),
            text("unnamed", "직무"), text("position", "직위")),
        section("personal", "이름", "PERSONAL", text("name", "성명"), text("birth", "생년월일")),
        section("education", "학력", "EDUCATION", text("school", "학교명")));
    private static final String SCHOOL = "education.university.schoolName";

    private final ReviewScenario scenario = ReviewScenario.loaded().ripen();

    @AfterEach
    void close() {
        scenario.close();
    }

    @Test
    @DisplayName("확인하면 체크를 둔 칸은 통과, 푼 칸은 뺌, 답이 없던 칸은 채우지 않음으로 정책이 된다")
    void confirmationBecomesPolicy() {
        String revision = scenario.sheets().sheet(SITE).revision();

        ReviewDecisionResponse response = decide(revision, SIGNATURE.get("department"));

        assertThat(response).isEqualTo(new ReviewDecisionResponse(3, 1, 1));
        SitePolicy policy = scenario.store().activePolicy(SITE).orElseThrow();
        assertThat(policy.host()).isEqualTo(HOST);
        assertThat(policy.generation()).isEqualTo(1);
        assertThat(policy.version()).isEqualTo(1);
        assertThat(policy.decidedOn()).isEqualTo(scenario.today());
        Map<String, PolicyField> fields = bySignature(policy);
        assertThat(fields).hasSize(5);
        assertThat(fields.get(SIGNATURE.get("company"))).isEqualTo(PolicyField.decided(SIGNATURE.get("company"),
            Decision.APPROVED, "회사명", "경력", "CAREER", "TEXT", ReviewAnswer.of(COMPANY, null, null), 0.91,
            ReviewAnswer.of(COMPANY, null, null)));
        assertThat(fields.get(SIGNATURE.get("department")).decision()).isEqualTo(Decision.EXCLUDED);
        assertThat(fields.get(SIGNATURE.get("department")).aiConfidence()).isEqualTo(0.7);
        assertThat(fields.get(SIGNATURE.get("position")).decision()).isEqualTo(Decision.UNFILLED);
        assertThat(fields.get(SIGNATURE.get("name")).shownAnswer())
            .isEqualTo(ReviewAnswer.of(null, "NAME:KOREAN_FULL_NAME", null));
        assertThat(fields).doesNotContainKey(SIGNATURE.get("unnamed"));
    }

    @Test
    @DisplayName("확인에 성공하면 같은 서버의 정책 사본에 바로 반영되고 그 장은 목록에서 사라진다")
    void confirmationReachesTheCopyAndClosesTheSheet() {
        decide(scenario.sheets().sheet(SITE).revision());

        assertThat(scenario.copy().decisionsOf(SITE).of(SIGNATURE.get("company")))
            .hasValueSatisfying(decision -> assertThat(decision.decision()).isEqualTo(Decision.APPROVED));
        assertThat(scenario.copy().decisionsOf(SITE).version()).isEqualTo(1);
        assertThat(scenario.sheets().sheets().sheets()).isEmpty();
        assertRejected(() -> scenario.sheets().sheet(SITE), Reason.NO_SHEET);
        assertThat(scenario.sheets().summary().policies()).isEqualTo(1);
    }

    @Test
    @DisplayName("장을 연 뒤 내용이 달라졌으면 확인을 받지 않고 정책도 생기지 않는다")
    void staleRevisionIsRejected() {
        String opened = scenario.sheets().sheet(SITE).revision();
        scenario.observe(answers().answered("birth", null, 0.3).build());

        assertRejected(() -> decide(opened), Reason.SHEET_CHANGED);

        assertThat(scenario.store().allPolicies()).isEmpty();
        assertThat(scenario.copy().decisionsOf(SITE).of(SIGNATURE.get("company"))).isEmpty();
    }

    @Test
    @DisplayName("요청 수와 날짜만 늘었으면 연 장 그대로 확인된다")
    void moreRequestsDoNotRejectConfirmation() {
        String opened = scenario.sheets().sheet(SITE).revision();
        scenario.nextDay();
        scenario.observe(answers().build());

        assertThat(decide(opened)).isEqualTo(new ReviewDecisionResponse(4, 0, 1));
    }

    @Test
    @DisplayName("장에 없는 칸이나 체크가 없는 채우지 않는 칸을 빼 달라고 하면 받지 않는다")
    void unknownSignatureIsRejected() {
        String revision = scenario.sheets().sheet(SITE).revision();

        assertRejected(() -> decide(revision, "f".repeat(64)), Reason.UNKNOWN_FIELD);
        assertRejected(() -> decide(revision, SIGNATURE.get("position")), Reason.UNKNOWN_FIELD);
        assertRejected(() -> decide(revision, SIGNATURE.get("unnamed")), Reason.UNKNOWN_FIELD);

        assertThat(scenario.store().allPolicies()).isEmpty();
    }

    @Test
    @DisplayName("검토를 기다리는 장이 없는 사이트의 확인은 받지 않는다")
    void siteWithoutSheetIsRejected() {
        assertRejected(() -> scenario.decisions().decide("0".repeat(32), new ReviewDecisionRequest("x", List.of())),
            Reason.NO_SHEET);
    }

    @Test
    @DisplayName("같은 장에 확인이 겹치면 하나만 정책이 되고 늦은 쪽은 거절된다")
    void overlappingConfirmationsKeepOnlyOne() {
        String revision = scenario.sheets().sheet(SITE).revision();
        List<ReviewDecisionResponse> first = new ArrayList<>();
        scenario.store().beforeNextPolicyWrite(() -> first.add(decide(revision, SIGNATURE.get("company"))));

        assertRejected(() -> decide(revision), Reason.SHEET_CHANGED);

        assertThat(first).containsExactly(new ReviewDecisionResponse(3, 1, 1));
        SitePolicy policy = scenario.store().activePolicy(SITE).orElseThrow();
        assertThat(scenario.store().allPolicies()).containsExactly(policy);
        assertThat(bySignature(policy).get(SIGNATURE.get("company")).decision()).isEqualTo(Decision.EXCLUDED);
        assertThat(scenario.copy().decisionsOf(SITE).of(SIGNATURE.get("company")))
            .hasValueSatisfying(decision -> assertThat(decision.decision()).isEqualTo(Decision.EXCLUDED));
    }

    @Test
    @DisplayName("정책이 있는 사이트에 새 후보 칸이 생기면 다시 검토 대기가 되고 확인하면 앞의 결정에 더해진다")
    void newCandidateIsAddedToExistingPolicy() {
        decide(scenario.sheets().sheet(SITE).revision(), SIGNATURE.get("department"));
        scenario.observe(answers(WIDER).answered("school", SCHOOL, 0.9).complete("career", "personal", "education")
            .build());
        assertThat(scenario.sheets().sheets().sheets()).isEmpty();

        scenario.observe(answers(WIDER).answered("school", SCHOOL, 0.9).complete("career", "personal", "education")
            .build());

        assertThat(scenario.sheets().sheets().sheets()).extracting(Sheet::waitingFields, Sheet::cause)
            .containsExactly(tuple(1L, ReviewCause.NEW_FIELD));
        ReviewSheetResponse sheet = scenario.sheets().sheet(SITE);
        assertThat(sheet.sections()).singleElement().satisfies(section ->
            assertThat(section.fields()).extracting(Row::signature)
                .containsExactly(Exchanges.SIGNATURES.of(WIDER).get("school")));

        assertThat(decide(sheet.revision())).isEqualTo(new ReviewDecisionResponse(1, 0, 0));

        SitePolicy policy = scenario.store().activePolicy(SITE).orElseThrow();
        assertThat(policy.version()).isEqualTo(2);
        assertThat(policy.fields()).hasSize(6);
        assertThat(bySignature(policy).get(SIGNATURE.get("department")).decision()).isEqualTo(Decision.EXCLUDED);
        assertThat(scenario.copy().decisionsOf(SITE).version()).isEqualTo(2);
    }

    @Test
    @DisplayName("다시 볼 칸은 지금 답과 AI의 새 답이 함께 나오고 그대로 통과시키면 그 새 답이 감시의 기준이 된다")
    void reviewFieldKeptAsIs() {
        decide(scenario.sheets().sheet(SITE).revision());
        markForReview("company", ReviewAnswer.of(DEPARTMENT, null, null));

        assertThat(scenario.sheets().sheets().sheets()).extracting(Sheet::waitingFields, Sheet::cause)
            .containsExactly(tuple(1L, ReviewCause.MISMATCH));
        ReviewSheetResponse sheet = scenario.sheets().sheet(SITE);
        assertThat(sheet.sections()).singleElement().satisfies(section ->
            assertThat(section.fields()).containsExactly(new Row(SIGNATURE.get("company"), "회사명", "TEXT",
                "테스트상사", COMPANY, null, null, 3, false, false, false,
                new Review("정산개발팀", DEPARTMENT, null))));

        assertThat(decide(sheet.revision())).isEqualTo(new ReviewDecisionResponse(1, 0, 0));

        PolicyField company = bySignature(scenario.store().activePolicy(SITE).orElseThrow())
            .get(SIGNATURE.get("company"));
        assertThat(company.decision()).isEqualTo(Decision.APPROVED);
        assertThat(company.review()).isFalse();
        assertThat(company.mismatches()).isZero();
        assertThat(company.watchAnswer()).isEqualTo(ReviewAnswer.of(DEPARTMENT, null, null));
        assertThat(company.aiAnswer()).isEqualTo(ReviewAnswer.of(COMPANY, null, null));
        assertThat(company.shownAnswer()).isEqualTo(ReviewAnswer.of(COMPANY, null, null));
        assertThat(scenario.sheets().sheets().sheets()).isEmpty();
    }

    @Test
    @DisplayName("다시 볼 칸의 체크를 풀면 뺀 칸이 된다")
    void reviewFieldExcluded() {
        decide(scenario.sheets().sheet(SITE).revision());
        markForReview("company", ReviewAnswer.of(DEPARTMENT, null, null));

        decide(scenario.sheets().sheet(SITE).revision(), SIGNATURE.get("company"));

        PolicyField company = bySignature(scenario.store().activePolicy(SITE).orElseThrow())
            .get(SIGNATURE.get("company"));
        assertThat(company.decision()).isEqualTo(Decision.EXCLUDED);
        assertThat(company.review()).isFalse();
        assertThat(scenario.copy().decisionsOf(SITE).of(SIGNATURE.get("company")))
            .hasValueSatisfying(decision -> assertThat(decision.decision()).isEqualTo(Decision.EXCLUDED));
    }

    @Test
    @DisplayName("정책 목록은 사이트별 칸 수, 확인한 날짜, 마지막 요청 날짜, 빠진 횟수, 기다리는 칸 수를 준다")
    void policyListShowsCountsAndDates() {
        decide(scenario.sheets().sheet(SITE).revision(), SIGNATURE.get("department"));
        String decidedOn = scenario.today();
        scenario.nextDay();
        scenario.observe(answers().build());
        SitePolicy policy = scenario.store().activePolicy(SITE).orElseThrow();
        List<PolicyField> counted = policy.fields().stream()
            .map(field -> field.decision() == Decision.APPROVED ? skipped(field, 2) : field).toList();
        scenario.store().replace(policy, new SitePolicy(policy.id(), policy.siteId(), policy.host(),
            policy.generation(), policy.version(), policy.docVersion() + 1, null, policy.decidedOn(), counted),
            Durability.JOURNALED);

        assertThat(scenario.sheets().policies().policies()).containsExactly(new Policy(SITE, HOST,
            "https://" + HOST, 3, 1, 1, decidedOn, scenario.today(), 6, 0));
    }

    @Test
    @DisplayName("정책을 저장하지 못하면 실패로 알리고 정책 사본은 그대로다")
    void storeFailureLeavesCopyUntouched() {
        String revision = scenario.sheets().sheet(SITE).revision();
        scenario.store().beforeNextPolicyWrite(() -> scenario.store().unavailable(true));

        assertThatThrownBy(() -> decide(revision)).isInstanceOf(DataAccessException.class);

        scenario.store().unavailable(false);
        assertThat(scenario.store().allPolicies()).isEmpty();
        assertThat(scenario.copy().decisionsOf(SITE).of(SIGNATURE.get("company"))).isEmpty();
    }

    @Test
    @DisplayName("정책 사본을 아직 올리지 못했으면 확인을 받지 않는다")
    void unavailableUntilCopyIsLoaded() {
        ReviewScenario cold = ReviewScenario.notLoaded();
        try {
            assertRejected(() -> cold.decisions().decide(SITE, new ReviewDecisionRequest("x", List.of())),
                Reason.NOT_LOADED);
        }
        finally {
            cold.close();
        }
    }

    private ReviewDecisionResponse decide(String revision, String... excluded) {
        return scenario.decisions().decide(SITE, new ReviewDecisionRequest(revision, List.of(excluded)));
    }

    /** 감시가 통과시킨 칸에 다시 보기를 붙인 것처럼 정책을 바꾼다. 결정이 바뀌는 쓰기라 결정 버전이 오른다. */
    private void markForReview(String candidateId, ReviewAnswer seenByWatch) {
        SitePolicy policy = scenario.store().activePolicy(SITE).orElseThrow();
        List<PolicyField> fields = policy.fields().stream()
            .map(field -> field.signature().equals(SIGNATURE.get(candidateId)) ? reviewed(field, seenByWatch) : field)
            .toList();
        SitePolicy marked = policy.redecided(policy.decidedOn(), fields);
        assertThat(scenario.store().replace(policy, marked, Durability.JOURNALED)).isTrue();
        scenario.copy().apply(marked);
    }

    private static PolicyField reviewed(PolicyField field, ReviewAnswer seenByWatch) {
        return new PolicyField(field.signature(), field.decision(), field.name(), field.sectionName(),
            field.category(), field.control(), field.aiAnswer(), field.aiConfidence(), field.shownAnswer(),
            field.watchAnswer(), seenByWatch, 2, field.skippedAlone());
    }

    private static PolicyField skipped(PolicyField field, long times) {
        return new PolicyField(field.signature(), field.decision(), field.name(), field.sectionName(),
            field.category(), field.control(), field.aiAnswer(), field.aiConfidence(), field.shownAnswer(),
            field.watchAnswer(), field.reviewAnswer(), field.mismatches(), times);
    }

    private static Map<String, PolicyField> bySignature(SitePolicy policy) {
        return policy.fields().stream().collect(Collectors.toMap(PolicyField::signature, Function.identity()));
    }

    private static void assertRejected(Runnable call, Reason reason) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(ReviewException.class,
            exception -> assertThat(exception.reason()).isEqualTo(reason));
    }
}
