package com.careerform.quality.service.review;

import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.request;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.section;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.text;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.common.domain.SectionCategories;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.generic.field.application.port.PolicyLookup;
import com.careerform.formanalysis.generic.field.domain.binding.DatePart;
import com.careerform.formanalysis.generic.field.domain.binding.DatePartBinding;
import com.careerform.formanalysis.generic.field.domain.decision.Inference;
import com.careerform.formanalysis.generic.field.domain.signature.FieldSignatures;
import com.careerform.formanalysis.generic.field.domain.signature.SiteKey;
import com.careerform.formanalysis.generic.field.domain.sitepolicy.Decision;
import com.careerform.formanalysis.generic.field.domain.sitepolicy.FieldAnswer;
import com.careerform.formanalysis.generic.field.domain.sitepolicy.FieldDecision;
import com.careerform.formanalysis.generic.field.domain.sitepolicy.SiteDecisions;
import com.careerform.quality.domain.review.PolicyField;
import com.careerform.quality.domain.review.ReviewAnswer;
import com.careerform.quality.domain.review.SitePolicy;
import com.careerform.quality.repository.review.InMemoryReviewStore;
import com.careerform.quality.repository.review.ReviewStore.Durability;

@DisplayName("정책 사본")
class PolicyCopyTest {

    private static final Instant NOW = Instant.parse("2030-01-03T00:00:00Z");
    private static final String HOST = "careers.example.test";
    private static final GenericFieldsRequest REQUEST = request(
        section("career", "경력", "CAREER", text("company", "회사명"), text("start", "입사일")));

    private static final String OTHER_HOST = "other-site.example.test";
    private static final GenericFieldsRequest OTHER_REQUEST = request(OTHER_HOST, "/apply",
        section("career", "경력", "CAREER", text("company", "회사명"), text("start", "입사일")));

    private final ProfileFields profileFields = new ProfileFields();
    private final FieldSignatures signatures = new FieldSignatures(new SectionCategories(profileFields));
    private final Map<String, String> bySignature = signatures.of(REQUEST);
    private final String siteId = SiteKey.of(HOST).siteId();
    private final InMemoryReviewStore store = new InMemoryReviewStore();
    private final PolicyCopy copy = new PolicyCopy(store, signatures, profileFields, List.of());

    @Test
    @DisplayName("올린 정책은 사이트와 칸 서명이 같은 칸에 결정과 두 답을 돌려준다")
    void loadedPolicyAnswersBySignature() {
        store.insert(policy(1));
        copy.refresh();

        PolicyLookup lookup = copy.lookUp(REQUEST);

        assertThat(lookup.recordable()).isTrue();
        assertThat(lookup.site()).isEqualTo(SiteKey.of(HOST));
        assertThat(lookup.signatures()).isEqualTo(bySignature);
        assertThat(lookup.decisions().generation()).isEqualTo(1);
        assertThat(lookup.decisions().version()).isEqualTo(1);
        assertThat(lookup.decisionOf("company")).contains(new FieldDecision(Decision.APPROVED,
            FieldAnswer.of("careers.career.companyName", null, null), 0.91,
            FieldAnswer.of("careers.career.companyName", null, null)));
        assertThat(lookup.decisionOf("start")).contains(new FieldDecision(Decision.APPROVED,
            FieldAnswer.of("careers.career.startDate", null, null), 0.72,
            FieldAnswer.of("careers.career.startDate", new DatePartBinding(DatePart.YEAR), Inference.PAIRED_DATE)));
    }

    @Test
    @DisplayName("다른 host의 요청과 정책에 없는 칸에는 결정이 없다")
    void otherSitesAndUnknownFieldsHaveNoDecision() {
        store.insert(policy(1));
        copy.refresh();

        PolicyLookup otherHost = copy.lookUp(request("other.example.test", "/apply",
            section("career", "경력", "CAREER", text("company", "회사명"))));
        PolicyLookup otherField = copy.lookUp(request(section("career", "경력", "CAREER", text("role", "직무"))));

        assertThat(otherHost.decisionOf("company")).isEmpty();
        assertThat(otherHost.recordable()).isTrue();
        assertThat(otherField.decisionOf("role")).isEmpty();
    }

    @Test
    @DisplayName("공고 주소가 달라도 host가 같으면 같은 정책이 답한다")
    void pathDoesNotSeparateSites() {
        store.insert(policy(1));
        copy.refresh();

        PolicyLookup lookup = copy.lookUp(request(HOST, "/jobs/999/apply",
            section("career", "경력", "CAREER", text("company", "회사명"), text("start", "입사일"))));

        assertThat(lookup.decisionOf("company")).isPresent();
    }

    @Test
    @DisplayName("한 번도 올리지 못했으면 결정이 없고 기록하지 않는다고 알린다")
    void notLoadedMeansNoDecisionsAndNoRecording() {
        store.insert(policy(1));

        PolicyLookup lookup = copy.lookUp(REQUEST);

        assertThat(copy.loaded()).isFalse();
        assertThat(lookup.recordable()).isFalse();
        assertThat(lookup.decisionOf("company")).isEmpty();
    }

    @Test
    @DisplayName("시작할 때 읽지 못하면 올리지 못한 채로 있다가 다음 갱신에서 정책을 되찾는다")
    void recoversAfterFailedFirstLoad() {
        store.insert(policy(1));
        store.unavailable(true);

        assertThatThrownBy(copy::refresh).isInstanceOf(RuntimeException.class);
        assertThat(copy.loaded()).isFalse();
        assertThat(copy.lookUp(REQUEST).decisionOf("company")).isEmpty();

        store.unavailable(false);
        copy.refresh();

        assertThat(copy.loaded()).isTrue();
        assertThat(copy.lookUp(REQUEST).decisionOf("company")).isPresent();
    }

    @Test
    @DisplayName("올린 뒤에 읽지 못하면 마지막 사본으로 계속 답한다")
    void keepsLastCopyWhenStoreFailsLater() {
        store.insert(policy(1));
        copy.refresh();
        store.unavailable(true);

        assertThatThrownBy(copy::refresh).isInstanceOf(RuntimeException.class);

        assertThat(copy.loaded()).isTrue();
        assertThat(copy.lookUp(REQUEST).decisionOf("company")).isPresent();
    }

    @Test
    @DisplayName("더 낮은 결정 버전의 정책으로는 바뀌지 않는다")
    void doesNotGoBackToLowerVersion() {
        SitePolicy first = policy(1);
        SitePolicy second = decided(first, Decision.EXCLUDED);
        copy.refresh();

        copy.apply(second);
        copy.apply(first);

        PolicyLookup lookup = copy.lookUp(REQUEST);
        assertThat(lookup.decisions().version()).isEqualTo(2);
        assertThat(lookup.decisionOf("company").orElseThrow().decision()).isEqualTo(Decision.EXCLUDED);
    }

    @Test
    @DisplayName("지운 사이트는 버전만 남긴 빈 항목이 되어 옛 정책이 되살아나지 않는다")
    void deletedSiteDoesNotComeBack() {
        SitePolicy active = policy(1);
        copy.refresh();
        copy.apply(active);

        copy.apply(active.archived(NOW));
        copy.apply(active);

        PolicyLookup lookup = copy.lookUp(REQUEST);
        assertThat(lookup.decisionOf("company")).isEmpty();
        assertThat(lookup.decisions().version()).isEqualTo(2);
        assertThat(lookup.recordable()).isTrue();
    }

    @Test
    @DisplayName("지운 뒤 다음 세대의 정책은 다시 답한다")
    void nextGenerationReplacesDeletedEntry() {
        SitePolicy first = policy(1);
        copy.refresh();
        copy.apply(first.archived(NOW));

        copy.apply(policy(2));

        PolicyLookup lookup = copy.lookUp(REQUEST);
        assertThat(lookup.decisions().generation()).isEqualTo(2);
        assertThat(lookup.decisionOf("company")).isPresent();
    }

    @Test
    @DisplayName("갱신이 확인보다 먼저 읽은 목록으로 돌아도 확인한 정책이 사라지지 않는다")
    void staleRefreshKeepsConfirmedPolicy() {
        copy.refresh();
        copy.apply(policy(1));

        copy.refresh();

        assertThat(copy.lookUp(REQUEST).decisionOf("company")).isPresent();
    }

    @Test
    @DisplayName("다른 서버가 지운 정책은 갱신에서 빈 항목이 된다")
    void refreshPicksUpDeletionMadeElsewhere() {
        SitePolicy active = policy(1);
        store.insert(active);
        copy.refresh();

        store.replace(active, active.archived(NOW), Durability.JOURNALED);
        copy.refresh();

        assertThat(copy.lookUp(REQUEST).decisionOf("company")).isEmpty();
    }

    @Test
    @DisplayName("이 버전이 읽을 수 없는 조합 방식이 든 정책은 그 사이트만 결정 없이 두고 나머지 정책은 올린다")
    void unreadablePolicyDoesNotBlockTheOthers() {
        store.insert(brokenPolicy(ReviewAnswer.of(null, "NAME:RECIPE_REMOVED_LATER", null)));
        store.insert(policy(1));

        copy.refresh();
        int afterFirst = store.policyReads();
        copy.refresh();

        assertThat(copy.loaded()).isTrue();
        assertThat(copy.lookUp(REQUEST).decisionOf("company")).isPresent();
        PolicyLookup unreadable = copy.lookUp(OTHER_REQUEST);
        assertThat(unreadable.decisionOf("company")).isEmpty();
        assertThat(unreadable.decisions().version()).isEqualTo(1);
        // 읽지 못한 정책은 결정 버전이 오를 때까지 다시 읽지 않는다.
        assertThat(store.policyReads()).isEqualTo(afterFirst);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("unknownAnswers")
    @DisplayName("이 버전이 모르는 추론 표시나 프로필 항목이 든 정책도 그 사이트만 결정 없이 둔다")
    void unknownAnswerIsNotAnswered(String unknown, ReviewAnswer answer) {
        store.insert(brokenPolicy(answer));
        store.insert(policy(1));

        copy.refresh();

        assertThat(copy.lookUp(REQUEST).decisionOf("company")).isPresent();
        assertThat(copy.lookUp(OTHER_REQUEST).decisionOf("company")).isEmpty();
    }

    @Test
    @DisplayName("갱신은 결정 버전이 오른 정책만 다시 읽는다")
    void refreshReadsOnlyRaisedPolicies() {
        SitePolicy active = policy(1);
        store.insert(active);
        copy.refresh();
        int afterFirst = store.policyReads();

        copy.refresh();
        assertThat(store.policyReads()).isEqualTo(afterFirst);

        store.replace(active, decided(active, Decision.EXCLUDED), Durability.JOURNALED);
        copy.refresh();

        assertThat(store.policyReads()).isEqualTo(afterFirst + 1);
        assertThat(copy.lookUp(REQUEST).decisionOf("company").orElseThrow().decision()).isEqualTo(Decision.EXCLUDED);
    }

    @Test
    @DisplayName("사본을 비우고 다시 올려도 같은 요청에 같은 결정을 낸다")
    void rebuiltCopyGivesSameDecisions() {
        store.insert(policy(1));
        copy.refresh();
        PolicyCopy rebuilt = new PolicyCopy(store, signatures, profileFields, List.of());

        rebuilt.refresh();

        assertThat(rebuilt.lookUp(REQUEST)).isEqualTo(copy.lookUp(REQUEST));
    }

    @Test
    @DisplayName("정책을 쓰지 않는 host는 정책이 있어도 결정이 없고 기록하지 않는다")
    void noPolicyHostIsLeftToTheModel() {
        store.insert(policy(1));
        PolicyCopy excluding = new PolicyCopy(store, signatures, profileFields, List.of("Careers.Example.Test"));
        excluding.refresh();

        PolicyLookup lookup = excluding.lookUp(REQUEST);

        assertThat(lookup.recordable()).isFalse();
        assertThat(lookup.decisionOf("company")).isEmpty();
        assertThat(excluding.usesPolicy(HOST)).isFalse();
    }

    @Test
    @DisplayName("올린 정책 수와 칸 수를 알려 주고 지운 사이트는 세지 않는다")
    void countsLoadedPoliciesAndFields() {
        SitePolicy active = policy(1);
        store.insert(active);
        copy.refresh();

        assertThat(copy.policies()).isEqualTo(1);
        assertThat(copy.fields()).isEqualTo(2);

        copy.apply(active.archived(NOW));

        assertThat(copy.policies()).isZero();
        assertThat(copy.fields()).isZero();
    }

    @Test
    @DisplayName("정책이 있는 사이트는 정책의 칸을 모두 받고 정책이 없는 사이트는 세대 0의 빈 결정을 받는다")
    void sitesReadTheirOwnDecisions() {
        store.insert(policy(1));
        copy.refresh();

        SiteDecisions none = copy.lookUp(OTHER_REQUEST).decisions();

        assertThat(copy.lookUp(REQUEST).decisions().bySignature()).containsOnlyKeys(bySignature.values());
        assertThat(none.bySignature()).isEmpty();
        assertThat(none.generation()).isZero();
    }

    private SitePolicy policy(long generation) {
        return SitePolicy.decide(siteId, HOST, generation, "2030-01-03", List.of(
            PolicyField.decided(bySignature.get("company"), Decision.APPROVED, "회사명", "경력", "CAREER", "TEXT",
                ReviewAnswer.of("careers.career.companyName", null, null), 0.91,
                ReviewAnswer.of("careers.career.companyName", null, null)),
            PolicyField.decided(bySignature.get("start"), Decision.APPROVED, "", "경력", "CAREER", "TEXT",
                ReviewAnswer.of("careers.career.startDate", null, null), 0.72,
                ReviewAnswer.of("careers.career.startDate", "DATE_PART:YEAR", "PAIRED_DATE"))));
    }

    /** 다른 사이트의 정책. 회사명 칸 하나를 주어진 답으로 통과시켰다. */
    private static Stream<Arguments> unknownAnswers() {
        return Stream.of(
            Arguments.of("추론 표시", ReviewAnswer.of("careers.career.companyName", null, "INFERENCE_REMOVED_LATER")),
            Arguments.of("프로필 항목", ReviewAnswer.of("careers.career.fieldRemovedLater", null, null)));
    }

    private SitePolicy brokenPolicy(ReviewAnswer answer) {
        return SitePolicy.decide(SiteKey.of(OTHER_HOST).siteId(), OTHER_HOST, 1, "2030-01-03", List.of(
            PolicyField.decided(bySignature.get("company"), Decision.APPROVED, "회사명", "경력", "CAREER", "TEXT",
                answer, 0.9, answer)));
    }

    /** 결정이 바뀐 다음 버전의 정책. 결정 버전과 문서 버전이 하나씩 오른다. */
    private static SitePolicy decided(SitePolicy policy, Decision decision) {
        List<PolicyField> fields = policy.fields().stream()
            .map(field -> PolicyField.decided(field.signature(), decision, field.name(), field.sectionName(),
                field.category(), field.control(), field.aiAnswer(), field.aiConfidence(), field.shownAnswer()))
            .toList();
        return policy.redecided("2030-01-04", fields);
    }
}
