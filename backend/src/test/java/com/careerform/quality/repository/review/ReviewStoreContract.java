package com.careerform.quality.repository.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.careerform.formanalysis.generic.field.domain.sitepolicy.Decision;
import com.careerform.quality.domain.review.NotifiedMark;
import com.careerform.quality.domain.review.ObservationSummary;
import com.careerform.quality.domain.review.PolicyField;
import com.careerform.quality.domain.review.PolicyVersion;
import com.careerform.quality.domain.review.ReviewAnswer;
import com.careerform.quality.domain.review.ReviewDaily;
import com.careerform.quality.domain.review.SiteObservation;
import com.careerform.quality.domain.review.SitePolicy;
import com.careerform.quality.repository.review.ReviewStore.Durability;

/** 메모리 구현과 MongoDB 구현이 똑같이 지켜야 하는 저장소 계약. */
abstract class ReviewStoreContract {

    private static final Instant NOW = Instant.parse("2030-01-03T00:00:00Z");
    private static final String SITE = "0123456789abcdef0123456789abcdef";
    private static final String OTHER_SITE = "fedcba9876543210fedcba9876543210";
    private static final String HOST = "careers.example.test";

    protected abstract ReviewStore store();

    @Test
    @DisplayName("사이트 관측은 한 번만 만들어지고 적용 중인 문서로 읽힌다")
    void observationIsInsertedOnce() {
        SiteObservation observation = SiteObservation.start(SITE, HOST, 1);

        assertThat(store().insert(observation)).isTrue();
        assertThat(store().insert(observation)).isFalse();
        assertThat(store().activeObservation(SITE)).contains(observation);
        assertThat(store().activeObservation(OTHER_SITE)).isEmpty();
    }

    @Test
    @DisplayName("관측은 읽은 문서 버전이 그대로일 때만 바뀐다")
    void observationIsReplacedOnlyAtReadVersion() {
        SiteObservation original = SiteObservation.start(SITE, HOST, 1);
        store().insert(original);
        SiteObservation marked = original.marked(NotifiedMark.of(1, 0));

        assertThat(store().replace(original, marked, Durability.ACKNOWLEDGED)).isTrue();
        assertThat(store().replace(original, original.marked(NotifiedMark.of(1, 9)), Durability.ACKNOWLEDGED))
            .isFalse();
        assertThat(store().activeObservation(SITE)).contains(marked);
    }

    @Test
    @DisplayName("문서 버전을 하나 올리지 않았거나 다른 문서로 바꾸려는 쓰기는 받지 않는다")
    void replaceRejectsWrongVersionStep() {
        SiteObservation original = SiteObservation.start(SITE, HOST, 1);
        store().insert(original);

        assertThatThrownBy(() -> store().replace(original, original, Durability.ACKNOWLEDGED))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> store().replace(original, SiteObservation.start(OTHER_SITE, HOST, 1)
            .marked(NotifiedMark.of(1, 0)), Durability.ACKNOWLEDGED)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("보관한 관측은 적용 중 조회에 나오지 않고 문서는 남는다")
    void archivedObservationIsKeptButNotActive() {
        SiteObservation original = SiteObservation.start(SITE, HOST, 1);
        store().insert(original);

        assertThat(store().replace(original, original.archived(NOW), Durability.JOURNALED)).isTrue();

        assertThat(store().activeObservation(SITE)).isEmpty();
        assertThat(store().activeObservations()).isEmpty();
        assertThat(store().latestGeneration(SITE)).isEqualTo(1);
    }

    @Test
    @DisplayName("보관 뒤의 다음 세대 관측은 앞 세대와 따로 저장된다")
    void nextGenerationIsStoredBesideArchivedOne() {
        SiteObservation first = SiteObservation.start(SITE, HOST, 1);
        store().insert(first);
        store().replace(first, first.archived(NOW), Durability.JOURNALED);
        SiteObservation second = SiteObservation.start(SITE, HOST, store().latestGeneration(SITE) + 1);

        assertThat(store().insert(second)).isTrue();

        assertThat(store().activeObservation(SITE)).contains(second);
        assertThat(second.generation()).isEqualTo(2);
    }

    @Test
    @DisplayName("관측 요약은 적용 중인 사이트마다 요청 수, 날짜, 후보 칸, 알린 표시를 담는다")
    void summariesListActiveSites() {
        SiteObservation first = SiteObservation.start(SITE, HOST, 1);
        SiteObservation second = SiteObservation.start(OTHER_SITE, "other.example.test", 3);
        store().insert(first);
        store().insert(second);
        store().replace(second, second.marked(NotifiedMark.of(3, 2)), Durability.ACKNOWLEDGED);

        List<ObservationSummary> summaries = store().activeObservations();

        assertThat(summaries).extracting(ObservationSummary::siteId).containsExactlyInAnyOrder(SITE, OTHER_SITE);
        ObservationSummary marked = summaries.stream()
            .filter(summary -> summary.siteId().equals(OTHER_SITE)).findFirst().orElseThrow();
        assertThat(marked.host()).isEqualTo("other.example.test");
        assertThat(marked.generation()).isEqualTo(3);
        assertThat(marked.notified()).isEqualTo(NotifiedMark.of(3, 2));
        assertThat(marked.candidates()).isEmpty();
    }

    @Test
    @DisplayName("사이트 정책은 확인으로 한 번만 만들어진다")
    void policyIsInsertedOnce() {
        SitePolicy policy = policy(SITE, 1);

        assertThat(store().insert(policy)).isTrue();
        assertThat(store().insert(policy)).isFalse();
        assertThat(store().activePolicy(SITE)).contains(policy);
        assertThat(store().activePolicy(OTHER_SITE)).isEmpty();
    }

    @Test
    @DisplayName("정책은 읽은 문서 버전이 그대로일 때만 바뀌어 사람의 결정이 다른 쓰기에 덮이지 않는다")
    void policyIsReplacedOnlyAtReadVersion() {
        SitePolicy original = policy(SITE, 1);
        store().insert(original);
        SitePolicy archived = original.archived(NOW);

        assertThat(store().replace(original, archived, Durability.JOURNALED)).isTrue();
        assertThat(store().replace(original, original.archived(NOW.plusSeconds(1)), Durability.JOURNALED)).isFalse();
    }

    @Test
    @DisplayName("보관한 정책은 적용 중 조회에 나오지 않고 세대 번호에는 남는다")
    void archivedPolicyIsKeptButNotActive() {
        SitePolicy original = policy(SITE, 4);
        store().insert(original);
        store().replace(original, original.archived(NOW), Durability.JOURNALED);

        assertThat(store().activePolicy(SITE)).isEmpty();
        assertThat(store().latestGeneration(SITE)).isEqualTo(4);
    }

    @Test
    @DisplayName("정책의 세대와 결정 버전은 보관한 정책까지 따로 읽을 수 있다")
    void policyVersionsListEveryPolicy() {
        SitePolicy deleted = policy(SITE, 1);
        store().insert(deleted);
        store().replace(deleted, deleted.archived(NOW), Durability.JOURNALED);
        store().insert(policy(SITE, 2));
        store().insert(policy(OTHER_SITE, 2));

        assertThat(store().policyVersions()).containsExactlyInAnyOrder(PolicyVersion.of(SITE, 1, 2, true),
            PolicyVersion.of(SITE, 2, 1, false), PolicyVersion.of(OTHER_SITE, 2, 1, false));
    }

    @Test
    @DisplayName("적용 중인 정책만 칸까지 통째로 읽는다")
    void activePoliciesListOnlyAppliedOnes() {
        SitePolicy kept = policy(SITE, 1);
        SitePolicy removed = policy(OTHER_SITE, 1);
        store().insert(kept);
        store().insert(removed);
        store().replace(removed, removed.archived(NOW), Durability.JOURNALED);

        assertThat(store().activePolicies()).containsExactly(kept);
    }

    @Test
    @DisplayName("정책의 칸 결정과 답은 저장했다 읽어도 그대로다")
    void policyFieldsSurviveRoundTrip() {
        SitePolicy policy = policy(SITE, 1);
        store().insert(policy);

        PolicyField field = store().activePolicy(SITE).orElseThrow().fields().getFirst();

        assertThat(field.decision()).isEqualTo(Decision.APPROVED);
        assertThat(field.aiAnswer()).isEqualTo(ReviewAnswer.of("careers.career.companyName", null, null));
        assertThat(field.shownAnswer()).isEqualTo(ReviewAnswer.of("careers.career.startDate", "DATE_PART:YEAR",
            "PAIRED_DATE"));
        assertThat(field.aiConfidence()).isEqualTo(0.91);
    }

    @Test
    @DisplayName("관측도 정책도 없는 사이트의 세대는 0이다")
    void unknownSiteHasNoGeneration() {
        assertThat(store().latestGeneration(SITE)).isZero();
    }

    @Test
    @DisplayName("일별 집계는 같은 날짜에 더해지고 날짜 순서로 읽힌다")
    void dailyCountsAccumulate() {
        store().addDaily("2030-01-02", 10, 0);
        store().addDaily("2030-01-03", 7, 3);
        store().addDaily("2030-01-03", 5, 2);
        store().addDaily("2029-12-31", 99, 99);

        assertThat(store().dailySince("2030-01-01")).containsExactly(
            ReviewDaily.of("2030-01-02", 10, 0), ReviewDaily.of("2030-01-03", 12, 5));
    }

    private static SitePolicy policy(String siteId, long generation) {
        PolicyField field = PolicyField.decided("sig-1", Decision.APPROVED, "company", "career", "CAREER", "TEXT",
            ReviewAnswer.of("careers.career.companyName", null, null), 0.91,
            ReviewAnswer.of("careers.career.startDate", "DATE_PART:YEAR", "PAIRED_DATE"));
        return SitePolicy.decide(siteId, HOST, generation, "2030-01-03", List.of(field));
    }
}
