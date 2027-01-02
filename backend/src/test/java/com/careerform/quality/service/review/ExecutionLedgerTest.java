package com.careerform.quality.service.review;

import static com.careerform.quality.service.review.ReviewScenario.FORM;
import static com.careerform.quality.service.review.ReviewScenario.SIGNATURE;
import static com.careerform.quality.service.review.ReviewScenario.SITE;
import static com.careerform.quality.service.review.ReviewScenario.reasked;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.generic.field.domain.FieldMapping;
import com.careerform.quality.QualityCollectionService.Report;
import com.careerform.quality.domain.QualityExecution.ClientState;
import com.careerform.quality.domain.QualityExecution.Reason;
import com.careerform.quality.domain.QualityExecution.Status;
import com.careerform.quality.domain.review.PolicyField;
import com.careerform.quality.domain.review.SitePolicy;
import com.careerform.quality.dto.request.ReviewDecisionRequest;

@DisplayName("이 칸만 빠진 횟수 집계")
class ExecutionLedgerTest {

    private static final String RUN = "run-1";
    private static final String SNAPSHOT = FORM.snapshotId();
    private static final List<String> EVERY_FIELD = List.of("company", "department", "unnamed", "position", "name",
        "birth");
    private static final String[] ALL_BUT_COMPANY = {"department", "unnamed", "name", "birth"};

    private final ReviewScenario scenario = ReviewScenario.loaded().ripen();
    private final AtomicInteger events = new AtomicInteger();

    @AfterEach
    void stop() {
        scenario.close();
    }

    @Test
    @DisplayName("통과시킨 칸이 사용자의 검토에서 빠지고 다른 칸은 쓰인 실행이 끝나면 그 칸의 횟수가 1 는다")
    void countsApprovedFieldLeftOutOfTheReview() throws InterruptedException {
        decide();
        scenario.handOff(scenario.decided().build());

        report(RUN, reviewed(SNAPSHOT), wrote(SNAPSHOT, ALL_BUT_COMPANY), finished(SNAPSHOT, Status.COMPLETED));

        assertThat(field("company").skippedAlone()).isEqualTo(1);
        assertThat(field("department").skippedAlone()).isZero();
        assertThat(policy().skippedAlone()).isEqualTo(1);
        // 참고 값만 바뀐다. 결정은 그대로라 결정 버전이 오르지 않는다.
        assertThat(policy().version()).isEqualTo(1);
        assertThat(scenario.sheets().policies().policies()).singleElement()
            .satisfies(row -> assertThat(row.skippedAlone()).isEqualTo(1));
    }

    @Test
    @DisplayName("보고가 여러 번에 나뉘어 와도 실행이 끝났다는 보고에서 한 번 센다")
    void countsOnceWhenTheRunFinishes() throws InterruptedException {
        decide();
        scenario.handOff(scenario.decided().build());

        report(RUN, reviewed(SNAPSHOT));
        report(RUN, wrote(SNAPSHOT, ALL_BUT_COMPANY));
        long beforeFinish = policy().skippedAlone();
        report(RUN, finished(SNAPSHOT, Status.COMPLETED));

        assertThat(beforeFinish).isZero();
        assertThat(field("company").skippedAlone()).isEqualTo(1);
    }

    @Test
    @DisplayName("쓰인 칸이 하나도 없는 실행은 채우기를 누르지 않은 것일 수 있어 세지 않는다")
    void runWithoutWrittenFieldIsNotCounted() throws InterruptedException {
        decide();
        scenario.handOff(scenario.decided().build());

        report(RUN, reviewed(SNAPSHOT), finished(SNAPSHOT, Status.COMPLETED));

        assertThat(policy().skippedAlone()).isZero();
    }

    @Test
    @DisplayName("쓰려고 시도한 칸은 쓰지 못했어도 검토에서 빠진 칸이 아니라 세지 않는다")
    void attemptedFieldIsNotCounted() throws InterruptedException {
        decide();
        scenario.handOff(scenario.decided().build());

        report(RUN, reviewed(SNAPSHOT), wrote(SNAPSHOT, ALL_BUT_COMPANY),
            entry(SNAPSHOT, Map.of("company", new ClientState(true, true, false, false, Reason.EXECUTION_FAILED))),
            finished(SNAPSHOT, Status.COMPLETED));

        assertThat(policy().skippedAlone()).isZero();
    }

    @ParameterizedTest
    @EnumSource(value = Reason.class, names = {"EXISTING_VALUE_PROTECTED", "UNSUPPORTED_CONTROL", "CONFLICT"})
    @DisplayName("마지막 사유가 검토에서 빠짐이 아닌 칸은 세지 않는다")
    void otherReasonIsNotCounted(Reason reason) throws InterruptedException {
        decide();
        scenario.handOff(scenario.decided().build());

        report(RUN, reviewed(SNAPSHOT), wrote(SNAPSHOT, ALL_BUT_COMPANY),
            entry(SNAPSHOT, Map.of("company", new ClientState(true, false, false, false, reason))),
            finished(SNAPSHOT, Status.COMPLETED));

        assertThat(policy().skippedAlone()).isZero();
    }

    @Test
    @DisplayName("뺀 칸, 채우지 않는 칸, 정책에 없는 칸은 검토에서 빠져도 세지 않는다")
    void onlyApprovedFieldsAreCounted() throws InterruptedException {
        decide("department");
        scenario.handOff(scenario.decided().build());

        // 부서는 뺀 칸, 직위는 채우지 않는 칸, 이름 없는 칸은 정책에 없는 칸, 생년월일은 통과시킨 칸이다.
        report(RUN, reviewed(SNAPSHOT), wrote(SNAPSHOT, "company", "name"), finished(SNAPSHOT, Status.COMPLETED));

        assertThat(field("department").skippedAlone()).isZero();
        assertThat(field("position").skippedAlone()).isZero();
        assertThat(field("birth").skippedAlone()).isEqualTo(1);
        assertThat(policy().skippedAlone()).isEqualTo(1);
    }

    @Test
    @DisplayName("취소로 끝난 실행은 세지 않고, 그 뒤에 완료 보고가 와도 세지 않는다")
    void cancelledRunIsNotCounted() throws InterruptedException {
        decide();
        scenario.handOff(scenario.decided().build());

        report(RUN, reviewed(SNAPSHOT), wrote(SNAPSHOT, ALL_BUT_COMPANY), finished(SNAPSHOT, Status.CANCELLED));
        report(RUN, reviewed(SNAPSHOT), wrote(SNAPSHOT, ALL_BUT_COMPANY), finished(SNAPSHOT, Status.COMPLETED));

        assertThat(policy().skippedAlone()).isZero();
    }

    @Test
    @DisplayName("같은 보고가 다시 와도 다시 늘지 않는다")
    void sameReportsAreCountedOnce() throws InterruptedException {
        decide();
        scenario.handOff(scenario.decided().build());
        Report[] reports = {reviewed(SNAPSHOT), wrote(SNAPSHOT, ALL_BUT_COMPANY),
            finished(SNAPSHOT, Status.COMPLETED)};

        report(RUN, reports);
        report(RUN, reports);
        report(RUN, reports[2]);

        assertThat(field("company").skippedAlone()).isEqualTo(1);
    }

    @Test
    @DisplayName("정책이 답한 응답 뒤 1시간이 지나 끝난 실행은 세지 않는다")
    void runFinishedAfterAnHourIsNotCounted() throws InterruptedException {
        decide();
        scenario.handOff(scenario.decided().build());
        report(RUN, reviewed(SNAPSHOT), wrote(SNAPSHOT, ALL_BUT_COMPANY));

        scenario.advance(Duration.ofHours(1));
        report(RUN, finished(SNAPSHOT, Status.COMPLETED));

        assertThat(policy().skippedAlone()).isZero();
    }

    @Test
    @DisplayName("1시간이 되기 직전에 끝난 실행은 센다")
    void runFinishedWithinAnHourIsCounted() throws InterruptedException {
        decide();
        scenario.handOff(scenario.decided().build());
        report(RUN, reviewed(SNAPSHOT), wrote(SNAPSHOT, ALL_BUT_COMPANY));

        scenario.advance(Duration.ofMinutes(59));
        report(RUN, finished(SNAPSHOT, Status.COMPLETED));

        assertThat(field("company").skippedAlone()).isEqualTo(1);
    }

    @Test
    @DisplayName("그 응답이 쓴 결정 버전이 달라졌으면 세지 않고 버린다")
    void countForAnOlderDecisionVersionIsDropped() throws InterruptedException {
        decide();
        scenario.handOff(scenario.decided().build());
        attachReviewByWatch();

        report(RUN, reviewed(SNAPSHOT), wrote(SNAPSHOT, ALL_BUT_COMPANY), finished(SNAPSHOT, Status.COMPLETED));

        assertThat(policy().version()).isEqualTo(2);
        assertThat(policy().skippedAlone()).isZero();
    }

    @Test
    @DisplayName("사이트를 지운 뒤 끝난 실행은 세지 않고 지운 정책이 되살아나지 않는다")
    void countAfterDeletionIsDropped() throws InterruptedException {
        decide();
        scenario.handOff(scenario.decided().build());
        scenario.deletion().delete(SITE);

        report(RUN, reviewed(SNAPSHOT), wrote(SNAPSHOT, ALL_BUT_COMPANY), finished(SNAPSHOT, Status.COMPLETED));

        assertThat(scenario.store().activePolicy(SITE)).isEmpty();
        assertThat(scenario.store().allPolicies()).singleElement()
            .satisfies(archived -> assertThat(archived.skippedAlone()).isZero());
    }

    @Test
    @DisplayName("실행마다 따로 모아 센다")
    void runsAreCountedSeparately() throws InterruptedException {
        decide();
        GenericFieldsRequest again = new GenericFieldsRequest(FORM.schemaVersion(), "snapshot-again", FORM.site(),
            FORM.sections(), FORM.supportedWriteCommands());
        scenario.handOff(scenario.decided().build());
        scenario.handOff(scenario.decided(again).build());

        report(RUN, reviewed(SNAPSHOT), wrote(SNAPSHOT, ALL_BUT_COMPANY));
        report("run-2", reviewed("snapshot-again"), wrote("snapshot-again", "company", "unnamed", "name", "birth"));
        report(RUN, finished(SNAPSHOT, Status.COMPLETED));
        report("run-2", finished("snapshot-again", Status.COMPLETED));

        assertThat(field("company").skippedAlone()).isEqualTo(1);
        assertThat(field("department").skippedAlone()).isEqualTo(1);
        assertThat(policy().skippedAlone()).isEqualTo(2);
    }

    @Test
    @DisplayName("정책이 통과시킨 칸이 없는 응답의 실행은 세지 않는다")
    void responseWithoutApprovedFieldIsNotTracked() throws InterruptedException {
        scenario.handOff(scenario.decided().build());
        decide();

        report(RUN, reviewed(SNAPSHOT), wrote(SNAPSHOT, ALL_BUT_COMPANY), finished(SNAPSHOT, Status.COMPLETED));

        assertThat(policy().skippedAlone()).isZero();
    }

    @Test
    @DisplayName("기억하는 응답은 1,000건까지이고 넘치면 가장 오래된 응답부터 잊는다")
    void keepsTheLatestThousandResponses() throws InterruptedException {
        decide();
        scenario.handOff(scenario.decided().build());
        for (int request = 0; request < 1_000; request++) {
            scenario.ledger().answered(scenario.decided(new GenericFieldsRequest(FORM.schemaVersion(),
                "snapshot-" + request, FORM.site(), FORM.sections(), FORM.supportedWriteCommands())).build());
        }

        report(RUN, reviewed(SNAPSHOT), wrote(SNAPSHOT, ALL_BUT_COMPANY), finished(SNAPSHOT, Status.COMPLETED));
        report("run-2", reviewed("snapshot-999"), wrote("snapshot-999", ALL_BUT_COMPANY),
            finished("snapshot-999", Status.COMPLETED));

        assertThat(field("company").skippedAlone()).isEqualTo(1);
    }

    /** 검토 대기 장을 그대로 확인한다. 적은 칸은 체크를 풀어 뺀다. */
    private void decide(String... excludedCandidateIds) {
        List<String> excluded = Arrays.stream(excludedCandidateIds).map(SIGNATURE::get).toList();
        String revision = scenario.sheets().sheet(SITE).revision();
        scenario.decisions().decide(SITE, new ReviewDecisionRequest(revision, excluded));
    }

    /** 감시가 회사명 칸에서 연속 두 번 다른 답을 봐 다시 보기를 붙인다. 결정 버전이 오른다. */
    private void attachReviewByWatch() {
        Map<String, FieldMapping> differs = Map.of("company",
            new FieldMapping(ReviewScenario.DEPARTMENT, 0.9, true, null));
        for (int turn = 0; turn < 2; turn++) {
            new PolicyWatch(scenario.store(), scenario.copy(), new WatchTurns())
                .watch(scenario.decided().reask(() -> reasked(differs)).build());
        }
    }

    /** 확장이 검토 계획을 만들 때 보내는 보고. 모든 칸이 아직 쓰이지 않았고 사유는 검토에서 빠짐이다. */
    private Report reviewed(String snapshotId) {
        Map<String, ClientState> fields = new LinkedHashMap<>();
        EVERY_FIELD.forEach(id -> fields.put(id, new ClientState(true, false, false, false, Reason.NOT_APPROVED)));
        return entry(snapshotId, fields);
    }

    /** 사용자가 채우기를 눌러 쓰인 칸의 보고. */
    private Report wrote(String snapshotId, String... candidateIds) {
        Map<String, ClientState> fields = new LinkedHashMap<>();
        Arrays.stream(candidateIds).forEach(id -> fields.put(id, new ClientState(true, true, true, true, null)));
        return entry(snapshotId, fields);
    }

    private Report finished(String snapshotId, Status status) {
        return new Report("event-" + events.incrementAndGet(), snapshotId, Map.of(), status);
    }

    private Report entry(String snapshotId, Map<String, ClientState> fields) {
        return new Report("event-" + events.incrementAndGet(), snapshotId, fields, null);
    }

    /** 실행 결과 보고를 받은 직후의 집계를 돌리고, 기록 스레드의 쓰기가 끝나기를 기다린다. */
    private void report(String runId, Report... reports) throws InterruptedException {
        scenario.ledger().reported(runId, List.of(reports));
        scenario.drain();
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
}
