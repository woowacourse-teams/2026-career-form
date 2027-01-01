package com.careerform.quality.service.review;

import static com.careerform.quality.service.review.ReviewScenario.COMPANY;
import static com.careerform.quality.service.review.ReviewScenario.DEPARTMENT;
import static com.careerform.quality.service.review.ReviewScenario.FORM;
import static com.careerform.quality.service.review.ReviewScenario.POSITION;
import static com.careerform.quality.service.review.ReviewScenario.SIGNATURE;
import static com.careerform.quality.service.review.ReviewScenario.SITE;
import static com.careerform.quality.service.review.ReviewScenario.WATCH_CALLS;
import static com.careerform.quality.service.review.ReviewScenario.reasked;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;

import com.careerform.formanalysis.generic.field.application.port.Exchange;
import com.careerform.formanalysis.generic.field.application.port.Reasked;
import com.careerform.formanalysis.generic.field.domain.FieldMapping;
import com.careerform.formanalysis.generic.field.domain.sitepolicy.FieldAnswer;
import com.careerform.formanalysis.generic.field.domain.sitepolicy.FieldDecision;
import com.careerform.quality.domain.review.AnswerCount;
import com.careerform.quality.domain.review.ObservedField;
import com.careerform.quality.domain.review.PolicyField;
import com.careerform.quality.domain.review.ReviewAnswer;
import com.careerform.quality.domain.review.ReviewCause;
import com.careerform.quality.domain.review.SiteObservation;
import com.careerform.quality.domain.review.SitePolicy;
import com.careerform.quality.dto.request.ReviewDecisionRequest;
import com.careerform.quality.repository.review.ReviewStore.Durability;

@DisplayName("통과시킨 정책의 감시")
class PolicyWatchTest {

    private static final FieldMapping NO_ANSWER = new FieldMapping(null, 0.0, true, null);
    private static final Map<String, FieldMapping> COMPANY_DIFFERS = Map.of("company", key(DEPARTMENT));
    private static final Map<String, FieldMapping> POSITION_ANSWERED = Map.of("position", key(POSITION));

    private final ReviewScenario scenario = ReviewScenario.loaded().ripen();
    private final AtomicInteger asked = new AtomicInteger();

    @AfterEach
    void stop() {
        scenario.close();
    }

    @Test
    @DisplayName("정책이 칸을 정한 요청의 1번째와 6번째에만 요청 전체를 AI에 다시 묻고 부른 호출 수를 센다")
    void reasksEveryFifthDecidedRequest() {
        decide();
        PolicyWatch watch = new PolicyWatch(scenario.store(), scenario.copy(), new WatchTurns());

        for (int request = 0; request < 10; request++) {
            watch.watch(scenario.decided().reask(() -> answer(Map.of())).build());
        }

        assertThat(asked).hasValue(2);
        assertThat(watch.calls()).isEqualTo(2L * WATCH_CALLS);
    }

    @Test
    @DisplayName("정책이 칸을 정하지 않은 요청은 세지 않고 다시 묻지 않는다")
    void ignoresRequestsWithoutDecidedFields() {
        PolicyWatch watch = new PolicyWatch(scenario.store(), scenario.copy(), new WatchTurns());

        watch.watch(scenario.decided().reask(() -> answer(Map.of())).build());
        decide();
        watch.watch(scenario.decided().reask(() -> answer(Map.of())).build());

        assertThat(asked).hasValue(1);
    }

    @Test
    @DisplayName("응답을 만들 때 AI 호출이 실패한 요청은 감시 차례여도 다시 묻지 않고 다음 요청이 차례가 된다")
    void failedRequestPassesTheTurnOn() {
        decide();
        PolicyWatch watch = new PolicyWatch(scenario.store(), scenario.copy(), new WatchTurns());

        watch.watch(scenario.decided().callFailed().reask(() -> answer(Map.of())).build());
        int afterFailure = asked.get();
        watch.watch(scenario.decided().reask(() -> answer(Map.of())).build());

        assertThat(afterFailure).isZero();
        assertThat(asked).hasValue(1);
    }

    @Test
    @DisplayName("AI가 기준과 다른 답을 내면 그 칸의 연속 횟수를 1 더하고 결정 버전은 그대로 둔다")
    void differentAnswerCountsOne() {
        decide();

        watchTurn(COMPANY_DIFFERS);

        assertThat(field("company").mismatches()).isEqualTo(1);
        assertThat(field("company").review()).isFalse();
        assertThat(field("department").mismatches()).isZero();
        assertThat(policy().version()).isEqualTo(1);
        assertThat(scenario.copy().decisionsOf(SITE).version()).isEqualTo(1);
    }

    @Test
    @DisplayName("AI의 새 답이 기준과 같으면 연속 횟수를 0으로 돌린다")
    void sameAnswerResetsTheCount() {
        decide();
        watchTurn(COMPANY_DIFFERS);

        watchTurn(Map.of());

        assertThat(field("company").mismatches()).isZero();
        assertThat(policy().version()).isEqualTo(1);
    }

    @Test
    @DisplayName("정책에는 답이 있는데 AI가 무응답이면 연속 횟수를 그대로 둔다")
    void abstentionKeepsTheCount() {
        decide();
        watchTurn(COMPANY_DIFFERS);

        watchTurn(Map.of("company", NO_ANSWER));

        assertThat(field("company").mismatches()).isEqualTo(1);
    }

    @Test
    @DisplayName("주 공급자가 모든 질문에 답하지 못한 섹션의 칸은 견주지 않는다")
    void incompleteSectionsAreNotCompared() {
        decide();

        watchTurn(reasked(Map.of("company", key(DEPARTMENT), "birth", key(COMPANY)), Set.of("personal")));

        assertThat(field("company").mismatches()).isZero();
        assertThat(field("birth").mismatches()).isEqualTo(1);
    }

    @Test
    @DisplayName("통과시킨 칸이 연속 2회 다르면 AI의 새 답과 함께 다시 볼 칸이 되고 정책은 계속 답한다")
    void approvedFieldGoesToReviewAfterTwoMismatches() {
        decide();
        watchTurn(COMPANY_DIFFERS);

        watchTurn(COMPANY_DIFFERS);

        assertThat(field("company").mismatches()).isEqualTo(2);
        assertThat(field("company").reviewAnswer()).isEqualTo(ReviewAnswer.of(DEPARTMENT, null, null));
        assertThat(policy().version()).isEqualTo(2);
        assertThat(scenario.copy().decisionsOf(SITE).version()).isEqualTo(2);
        assertThat(scenario.copy().lookUp(FORM).decisionOf("company")).map(FieldDecision::shownAnswer)
            .contains(FieldAnswer.of(COMPANY, null, null));
        assertThat(scenario.sheets().sheets().sheets()).singleElement().satisfies(sheet -> {
            assertThat(sheet.cause()).isEqualTo(ReviewCause.MISMATCH);
            assertThat(sheet.waitingFields()).isEqualTo(1);
        });
    }

    @Test
    @DisplayName("다시 볼 칸은 사람이 정할 때까지 다시 견주지 않아 결정 버전이 더 오르지 않는다")
    void fieldUnderReviewIsNotComparedAgain() {
        decide();
        watchTurn(COMPANY_DIFFERS);
        watchTurn(COMPANY_DIFFERS);

        watchTurn(Map.of("company", key(POSITION)));

        assertThat(field("company").mismatches()).isEqualTo(2);
        assertThat(field("company").reviewAnswer()).isEqualTo(ReviewAnswer.of(DEPARTMENT, null, null));
        assertThat(policy().version()).isEqualTo(2);
    }

    @Test
    @DisplayName("다시 볼 칸을 그대로 통과시킨 뒤에는 사람이 본 AI의 새 답과 견주어 같은 답에 다시 붙지 않는다")
    void keptFieldIsComparedWithTheAcceptedAnswer() {
        decide();
        watchTurn(COMPANY_DIFFERS);
        watchTurn(COMPANY_DIFFERS);
        decide();

        watchTurn(COMPANY_DIFFERS);
        watchTurn(COMPANY_DIFFERS);

        assertThat(field("company").review()).isFalse();
        assertThat(field("company").mismatches()).isZero();
        assertThat(policy().version()).isEqualTo(3);
    }

    @Test
    @DisplayName("채우지 않는 칸이 연속 2회 다르면 그 칸의 관측을 보관으로 옮기고 결정을 풀어 다시 AI가 답한다")
    void unfilledFieldIsReleasedAfterTwoMismatches() {
        decide();
        watchTurn(POSITION_ANSWERED);
        int afterFirst = field("position").mismatches();

        watchTurn(POSITION_ANSWERED);

        assertThat(afterFirst).isEqualTo(1);
        assertThat(policy().fields()).extracting(PolicyField::signature).doesNotContain(SIGNATURE.get("position"));
        assertThat(policy().version()).isEqualTo(2);
        assertThat(scenario.copy().lookUp(FORM).decisionOf("position")).isEmpty();
        assertThat(scenario.copy().lookUp(FORM).decisionOf("company")).isPresent();
        assertThat(observation().fields()).extracting(ObservedField::signature)
            .doesNotContain(SIGNATURE.get("position"));
        assertThat(observation().candidates()).doesNotContain(SIGNATURE.get("position"));
        assertThat(observation().archivedFields()).extracting(ObservedField::signature)
            .containsExactly(SIGNATURE.get("position"));
    }

    @Test
    @DisplayName("결정이 풀린 칸은 처음부터 다시 모아 2회 같은 답이 쌓이면 다시 후보가 된다")
    void releasedFieldIsCollectedFromScratch() {
        decide();
        watchTurn(POSITION_ANSWERED);
        watchTurn(POSITION_ANSWERED);

        scenario.observe(scenario.decided().build());
        boolean candidateAfterOne = observation().candidates().contains(SIGNATURE.get("position"));
        scenario.observe(scenario.decided().build());

        assertThat(candidateAfterOne).isFalse();
        assertThat(observed("position").seen()).isEqualTo(2);
        assertThat(observation().candidates()).contains(SIGNATURE.get("position"));
        assertThat(scenario.sheets().sheets().sheets()).singleElement()
            .satisfies(sheet -> assertThat(sheet.cause()).isEqualTo(ReviewCause.NEW_FIELD));
    }

    @Test
    @DisplayName("뺀 칸은 감시하지 않는다")
    void excludedFieldIsNotWatched() {
        decide("department");

        watchTurn(Map.of("department", key(COMPANY)));
        watchTurn(Map.of("department", key(COMPANY)));

        assertThat(field("department").mismatches()).isZero();
        assertThat(field("department").review()).isFalse();
        assertThat(policy().version()).isEqualTo(1);
    }

    @Test
    @DisplayName("그 요청이 쓴 결정 버전이 달라졌으면 감시 결과를 버린다")
    void resultOfAnOlderDecisionVersionIsDropped() {
        decide();
        Exchange answeredBefore = scenario.decided().reask(() -> answer(Map.of("birth", key(COMPANY)))).build();
        watchTurn(COMPANY_DIFFERS);
        watchTurn(COMPANY_DIFFERS);
        asked.set(0);

        new PolicyWatch(scenario.store(), scenario.copy(), new WatchTurns()).watch(answeredBefore);

        assertThat(field("birth").mismatches()).isZero();
        assertThat(policy().version()).isEqualTo(2);
        assertThat(asked).hasValue(0);
    }

    @Test
    @DisplayName("다시 묻는 사이 다른 확인이 먼저 쓰이면 그 결정을 덮지 않고 감시 결과를 버린다")
    void concurrentDecisionIsNotOverwritten() {
        decide();
        scenario.store().beforeNextPolicyWrite(() -> {
            SitePolicy current = policy();
            scenario.store().replace(current, current.redecided("2030-01-09", current.fields()),
                Durability.JOURNALED);
        });

        watchTurn(COMPANY_DIFFERS);

        assertThat(policy().version()).isEqualTo(2);
        assertThat(policy().decidedOn()).isEqualTo("2030-01-09");
        assertThat(field("company").mismatches()).isZero();
    }

    @Test
    @DisplayName("사이트를 지운 뒤 도착한 감시 결과는 버려지고 지운 정책이 되살아나지 않는다")
    void resultAfterDeletionIsDropped() {
        decide();
        Exchange answeredBefore = scenario.decided().reask(() -> answer(COMPANY_DIFFERS)).build();
        scenario.deletion().delete(SITE);

        new PolicyWatch(scenario.store(), scenario.copy(), new WatchTurns()).watch(answeredBefore);

        assertThat(scenario.store().activePolicy(SITE)).isEmpty();
        assertThat(scenario.store().allPolicies()).singleElement().satisfies(archived -> {
            assertThat(archived.archived()).isTrue();
            assertThat(archived.version()).isEqualTo(2);
            assertThat(archived.fields()).allSatisfy(field -> assertThat(field.mismatches()).isZero());
        });
        assertThat(scenario.copy().lookUp(FORM).decisionOf("company")).isEmpty();
        assertThat(asked).hasValue(0);
    }

    @Test
    @DisplayName("감시가 받은 답은 관측에 쌓이지 않는다")
    void watchAnswersAreNotObserved() {
        decide();
        long seenBefore = observed("unnamed").seen();

        scenario.observe(scenario.decided().reask(() -> answer(Map.of("unnamed", key(COMPANY)))).build());

        assertThat(asked).hasValue(1);
        assertThat(observed("unnamed").seen()).isEqualTo(seenBefore + 1);
        assertThat(observed("unnamed").aiAnswers()).extracting(AnswerCount::answer)
            .containsExactly(ReviewAnswer.of(POSITION, null, null));
    }

    @Test
    @DisplayName("결정 풀기에서 정책 쓰기가 실패하면 결정이 남아 있다가 다음 감시에서 풀린다")
    void releaseFinishesOnTheNextWatch() {
        decide();
        watchTurn(POSITION_ANSWERED);
        scenario.store().beforeNextPolicyWrite(() -> scenario.store().unavailable(true));

        assertThatThrownBy(() -> watchTurn(POSITION_ANSWERED)).isInstanceOf(DataAccessException.class);
        scenario.store().unavailable(false);
        int afterFailure = field("position").mismatches();
        boolean decidedAfterFailure = scenario.copy().lookUp(FORM).decisionOf("position").isPresent();
        watchTurn(POSITION_ANSWERED);

        // 관측을 먼저 보관하므로 정책 쓰기가 실패한 동안 결정은 남아 있다.
        assertThat(afterFailure).isEqualTo(1);
        assertThat(decidedAfterFailure).isTrue();
        assertThat(policy().fields()).extracting(PolicyField::signature).doesNotContain(SIGNATURE.get("position"));
        assertThat(scenario.copy().lookUp(FORM).decisionOf("position")).isEmpty();
        assertThat(observation().archivedFields()).extracting(ObservedField::signature)
            .containsExactly(SIGNATURE.get("position"));
    }

    /** 검토 대기 장을 그대로 확인한다. 적은 칸은 체크를 풀어 뺀다. */
    private void decide(String... excludedCandidateIds) {
        List<String> excluded = Arrays.stream(excludedCandidateIds).map(SIGNATURE::get).toList();
        String revision = scenario.sheets().sheet(SITE).revision();
        scenario.decisions().decide(SITE, new ReviewDecisionRequest(revision, excluded));
    }

    /** 감시 차례인 요청 하나. 요청 전체를 다시 물으면 표준 양식의 답에서 적은 칸만 바뀐 답이 온다. */
    private void watchTurn(Map<String, FieldMapping> changed) {
        watchTurn(reasked(changed));
    }

    private void watchTurn(Reasked reasked) {
        Exchange exchange = scenario.decided().reask(() -> {
            asked.incrementAndGet();
            return reasked;
        }).build();
        new PolicyWatch(scenario.store(), scenario.copy(), new WatchTurns()).watch(exchange);
    }

    private Reasked answer(Map<String, FieldMapping> changed) {
        asked.incrementAndGet();
        return reasked(changed);
    }

    private static FieldMapping key(String profileFieldKey) {
        return new FieldMapping(profileFieldKey, 0.9, true, null);
    }

    private SitePolicy policy() {
        return scenario.store().activePolicy(SITE).orElseThrow();
    }

    private PolicyField field(String candidateId) {
        return policy().fields().stream()
            .filter(field -> field.signature().equals(SIGNATURE.get(candidateId)))
            .findFirst()
            .orElseThrow();
    }

    private SiteObservation observation() {
        return scenario.store().activeObservation(SITE).orElseThrow();
    }

    private ObservedField observed(String candidateId) {
        return observation().fields().stream()
            .filter(field -> field.signature().equals(SIGNATURE.get(candidateId)))
            .findFirst()
            .orElseThrow();
    }
}
