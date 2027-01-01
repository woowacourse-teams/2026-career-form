package com.careerform.quality.service.review;

import static com.careerform.quality.service.review.ReviewScenario.SIGNATURE;
import static com.careerform.quality.service.review.ReviewScenario.SITE;
import static com.careerform.quality.service.review.ReviewScenario.answers;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;

import com.careerform.quality.domain.review.SiteObservation;
import com.careerform.quality.domain.review.SitePolicy;
import com.careerform.quality.dto.request.ReviewDecisionRequest;
import com.careerform.quality.exception.ReviewException;
import com.careerform.quality.exception.ReviewException.Reason;
import com.careerform.quality.repository.review.ReviewStore.Durability;

@DisplayName("사이트 삭제")
class SiteDeletionTest {

    private final ReviewScenario scenario = ReviewScenario.loaded().ripen();

    @AfterEach
    void close() {
        scenario.close();
    }

    @Test
    @DisplayName("지우면 정책과 관측이 삭제 시각과 함께 보관되고 정책 사본에서 빠진다")
    void deletionArchivesPolicyAndObservation() {
        confirm();

        scenario.deletion().delete(SITE);

        assertThat(scenario.store().activePolicy(SITE)).isEmpty();
        assertThat(scenario.store().activeObservation(SITE)).isEmpty();
        assertThat(scenario.store().allPolicies()).singleElement().satisfies(policy -> {
            assertThat(policy.archivedAt()).isEqualTo(scenario.clock().instant());
            assertThat(policy.version()).isEqualTo(2);
            assertThat(policy.fields()).hasSize(5);
        });
        assertThat(scenario.store().allObservations()).singleElement().satisfies(observation -> {
            assertThat(observation.archivedAt()).isEqualTo(scenario.clock().instant());
            assertThat(observation.requests()).isEqualTo(3);
        });
        assertThat(scenario.siteDecisions().of(SIGNATURE.get("company"))).isEmpty();
        assertThat(scenario.siteDecisions().version()).isEqualTo(2);
        assertThat(scenario.sheets().policies().policies()).isEmpty();
        assertThat(scenario.sheets().summary().policies()).isZero();
    }

    @Test
    @DisplayName("지운 사이트는 다음 세대의 관측을 처음부터 다시 모아야 검토 대기에 나온다")
    void deletedSiteStartsOver() {
        confirm();
        scenario.deletion().delete(SITE);

        scenario.observe(answers().build());

        SiteObservation restarted = scenario.store().activeObservation(SITE).orElseThrow();
        assertThat(restarted.generation()).isEqualTo(2);
        assertThat(restarted.requests()).isEqualTo(1);
        assertThat(scenario.sheets().sheets().sheets()).isEmpty();

        scenario.observe(answers().build());
        scenario.nextDay();
        scenario.observe(answers().build());

        assertThat(scenario.sheets().sheets().sheets()).hasSize(1);
        assertThat(scenario.store().allObservations()).hasSize(2);
    }

    @Test
    @DisplayName("정책 없이 검토를 기다리던 장도 지울 수 있다")
    void waitingSheetCanBeDeleted() {
        scenario.deletion().delete(SITE);

        assertThat(scenario.store().activeObservation(SITE)).isEmpty();
        assertThat(scenario.store().allObservations()).singleElement()
            .satisfies(observation -> assertThat(observation.archivedAt()).isNotNull());
        assertThat(scenario.sheets().sheets().sheets()).isEmpty();
    }

    @Test
    @DisplayName("정책도 관측도 없는 사이트를 지워도 실패하지 않고 두 번 지워도 결과가 같다")
    void deletingNothingSucceeds() {
        scenario.deletion().delete("0".repeat(32));
        confirm();
        scenario.deletion().delete(SITE);
        List<SitePolicy> archived = scenario.store().allPolicies();

        scenario.deletion().delete(SITE);

        assertThat(scenario.store().allPolicies()).isEqualTo(archived);
    }

    @Test
    @DisplayName("정책만 보관하고 멈추면 실패로 알리고, 다시 지우면 남은 관측을 보관한다")
    void partialFailureFinishesOnRetry() {
        confirm();
        scenario.store().failObservationWrites(true);

        assertThatThrownBy(() -> scenario.deletion().delete(SITE)).isInstanceOf(DataAccessException.class);

        assertThat(scenario.store().activePolicy(SITE)).isEmpty();
        assertThat(scenario.siteDecisions().of(SIGNATURE.get("company"))).isEmpty();
        assertThat(scenario.store().activeObservation(SITE)).isPresent();

        scenario.store().failObservationWrites(false);
        scenario.deletion().delete(SITE);

        assertThat(scenario.store().activeObservation(SITE)).isEmpty();
        assertThat(scenario.store().allPolicies()).hasSize(1);
    }

    @Test
    @DisplayName("기록과 겹쳐 관측 쓰기가 어긋나면 다시 읽어 보관한다")
    void retriesWhenRecorderWritesInBetween() {
        scenario.store().conflictObservationWrites(2);

        scenario.deletion().delete(SITE);

        assertThat(scenario.store().activeObservation(SITE)).isEmpty();
    }

    @Test
    @DisplayName("계속 어긋나 보관하지 못했으면 성공으로 답하지 않는다")
    void reportsFailureWhenStillActive() {
        scenario.store().conflictObservationWrites(100);

        assertThatThrownBy(() -> scenario.deletion().delete(SITE)).isInstanceOfSatisfying(ReviewException.class,
            exception -> assertThat(exception.reason()).isEqualTo(Reason.NOT_ARCHIVED));
    }

    @Test
    @DisplayName("정책 사본을 아직 올리지 못했으면 삭제를 받지 않는다")
    void unavailableUntilCopyIsLoaded() {
        ReviewScenario cold = ReviewScenario.notLoaded();
        try {
            assertThatThrownBy(() -> cold.deletion().delete(SITE)).isInstanceOfSatisfying(ReviewException.class,
                exception -> assertThat(exception.reason()).isEqualTo(Reason.NOT_LOADED));
        }
        finally {
            cold.close();
        }
    }

    @Test
    @DisplayName("정책 보관이 저장소에는 적혔는데 사본에 반영되지 못한 뒤 다시 지우면 사본에서도 빠진다")
    void retryAfterHalfAppliedDeletionSyncsTheCopy() {
        confirm();
        SitePolicy policy = scenario.store().activePolicy(SITE).orElseThrow();
        // 첫 삭제가 정책을 보관한 직후 예외로 끝난 상태다. 저장소에는 보관됐고 사본은 옛 결정을 들고 있다.
        scenario.store().replace(policy, policy.archived(scenario.clock().instant()), Durability.JOURNALED);
        assertThat(scenario.siteDecisions().of(SIGNATURE.get("company"))).isPresent();

        scenario.deletion().delete(SITE);

        assertThat(scenario.siteDecisions().of(SIGNATURE.get("company"))).isEmpty();
        assertThat(scenario.store().activeObservation(SITE)).isEmpty();
    }

    @Test
    @DisplayName("다시 지울 때 관측 보관이 계속 어긋나 실패로 끝나도 사본에서는 먼저 빠진다")
    void retryDropsTheCopyBeforeArchivingTheObservation() {
        confirm();
        SitePolicy policy = scenario.store().activePolicy(SITE).orElseThrow();
        scenario.store().replace(policy, policy.archived(scenario.clock().instant()), Durability.JOURNALED);
        scenario.store().conflictObservationWrites(100);

        assertThatThrownBy(() -> scenario.deletion().delete(SITE)).isInstanceOfSatisfying(ReviewException.class,
            exception -> assertThat(exception.reason()).isEqualTo(Reason.NOT_ARCHIVED));

        assertThat(scenario.siteDecisions().of(SIGNATURE.get("company"))).isEmpty();
    }

    private void confirm() {
        String revision = scenario.sheets().sheet(SITE).revision();
        scenario.decisions().decide(SITE, new ReviewDecisionRequest(revision, List.of()));
    }
}
