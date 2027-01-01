package com.careerform.quality.review;

import static com.careerform.quality.service.review.ReviewScenario.BIRTH;
import static com.careerform.quality.service.review.ReviewScenario.COMPANY;
import static com.careerform.quality.service.review.ReviewScenario.DEPARTMENT;
import static com.careerform.quality.service.review.ReviewScenario.FORM;
import static com.careerform.quality.service.review.ReviewScenario.HOST;
import static com.careerform.quality.service.review.ReviewScenario.POSITION;
import static com.careerform.quality.service.review.ReviewScenario.SIGNATURE;
import static com.careerform.quality.service.review.ReviewScenario.SITE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;

import com.careerform.formanalysis.common.domain.FieldInteractionPolicy;
import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.generic.field.api.dto.response.GenericFieldsResponse;
import com.careerform.formanalysis.generic.field.application.port.Exchange;
import com.careerform.formanalysis.generic.field.application.port.FieldObservations;
import com.careerform.formanalysis.generic.field.application.service.GenericFieldsService;
import com.careerform.formanalysis.generic.field.domain.sitepolicy.Decision;
import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider;
import com.careerform.formanalysis.policy.application.routing.FormAnalysisRouter;
import com.careerform.formanalysis.policy.application.routing.TestRouters;
import com.careerform.quality.QualityCollectionService.Report;
import com.careerform.quality.domain.QualityExecution.ClientState;
import com.careerform.quality.domain.QualityExecution.Reason;
import com.careerform.quality.domain.QualityExecution.Status;
import com.careerform.quality.domain.review.PolicyField;
import com.careerform.quality.domain.review.ReviewAnswer;
import com.careerform.quality.domain.review.ReviewCause;
import com.careerform.quality.domain.review.SitePolicy;
import com.careerform.quality.dto.request.ReviewDecisionRequest;
import com.careerform.quality.dto.response.ReviewDecisionResponse;
import com.careerform.quality.dto.response.ReviewSheetResponse.Row;
import com.careerform.quality.dto.response.ReviewSheetsResponse.Sheet;
import com.careerform.quality.exception.ReviewException;
import com.careerform.quality.service.review.PolicyWatch;
import com.careerform.quality.service.review.ReviewScenario;
import com.careerform.quality.service.review.WatchTurns;

/**
 * 칸 매칭 서비스부터 관측, 검토, 정책 응답, 감시, 삭제까지 실제 부품을 이어 붙여 본다.
 * 모델만 정해 둔 답을 돌려주는 분석기로 바꾸고 저장소는 메모리 구현을 쓴다.
 */
@DisplayName("검토 흐름 전체 시나리오")
class ReviewFlowTest {

    private static final List<String> EVERY_FIELD = List.of("company", "department", "unnamed", "position", "name",
        "birth");

    private final ReviewScenario scenario = ReviewScenario.loaded();
    private final StubAnalyzer analyzer = new StubAnalyzer()
        .answer("company", COMPANY, 0.91)
        .answer("department", DEPARTMENT, 0.7)
        .answer("unnamed", POSITION, 0.9)
        .answer("birth", BIRTH, 0.95);
    private final List<Exchange> handedOff = new ArrayList<>();
    private final GenericFieldsService service = service(scenario);

    @AfterEach
    void stop() {
        scenario.close();
    }

    @Test
    @DisplayName("쌓인 요청이 검토 대기가 되고, 확인한 답이 정책으로 나가고, AI의 답이 달라지면 다시 볼 칸이 되고, 지우면 처음으로 돌아간다")
    void runsFromObservationToDeletion() throws InterruptedException {
        // 쌓임. 정책이 없는 사이트는 같은 요청을 두 번 보내면 두 번 모두 AI를 부른다.
        analyze();
        analyze();
        assertThat(analyzer.wholeRequests()).isEqualTo(2);
        assertThat(waiting()).isEmpty();

        // 검토 대기. 요청이 3건이고 이틀에 걸쳐 왔다.
        scenario.nextDay();
        analyze();
        assertThat(waiting()).singleElement().satisfies(sheet -> {
            assertThat(sheet.host()).isEqualTo(HOST);
            assertThat(sheet.cause()).isEqualTo(ReviewCause.NEW_SITE);
            assertThat(sheet.requests()).isEqualTo(3);
            assertThat(sheet.days()).isEqualTo(2);
        });

        // 확인. 부서만 체크를 풀어 뺀다. 이름 없는 칸(직무)은 장에 나오지 않는다.
        assertThat(decide("department")).isEqualTo(new ReviewDecisionResponse(3, 1, 1));
        assertThat(waiting()).isEmpty();

        // 정책 응답. 정한 칸은 정책이 답하고 AI에는 남은 칸만 묻는다.
        GenericFieldsResponse byPolicy = analyze();
        assertThat(keyOf(byPolicy, "company")).isEqualTo(COMPANY);
        assertThat(keyOf(byPolicy, "department")).isNull();
        assertThat(keyOf(byPolicy, "birth")).isEqualTo(BIRTH);
        assertThat(analyzer.partialRequests()).last().isEqualTo(Set.of("unnamed"));

        // 감시. 정책이 답한 첫 요청은 응답 뒤에 요청 전체를 다시 묻는다. 답이 같아 달라지는 것이 없다.
        assertThat(analyzer.wholeRequests()).isEqualTo(4);
        assertThat(scenario.watch().calls()).isEqualTo(2);
        assertThat(field("company").mismatches()).isZero();

        // AI의 답이 달라진다. 6번째와 11번째 요청이 감시 차례이고 연속 두 번 다르면 다시 볼 칸이 된다.
        analyzer.answer("company", DEPARTMENT, 0.9);
        for (int request = 0; request < 10; request++) {
            analyze();
        }
        assertThat(analyzer.wholeRequests()).isEqualTo(6);
        assertThat(waiting()).singleElement()
            .satisfies(sheet -> assertThat(sheet.cause()).isEqualTo(ReviewCause.MISMATCH));
        assertThat(rows()).singleElement().satisfies(row -> {
            assertThat(row.signature()).isEqualTo(SIGNATURE.get("company"));
            assertThat(row.profileFieldKey()).isEqualTo(COMPANY);
            assertThat(row.review().profileFieldKey()).isEqualTo(DEPARTMENT);
        });
        // 사람이 다시 정할 때까지 정책이 지금 답을 계속 낸다.
        assertThat(keyOf(analyze(), "company")).isEqualTo(COMPANY);

        // 삭제. 정책이 답하지 않고 다시 AI가 답하며, 갱신이 돌아도 되살아나지 않는다.
        scenario.deletion().delete(SITE);
        assertThat(waiting()).isEmpty();
        assertThat(scenario.sheets().policies().policies()).isEmpty();
        assertThat(keyOf(analyze(), "company")).isEqualTo(DEPARTMENT);
        scenario.copy().refresh();
        assertThat(scenario.copy().lookUp(FORM).decidedCandidateIds()).isEmpty();
        // 지운 정책은 보관돼 남는다.
        assertThat(scenario.store().allPolicies()).singleElement()
            .satisfies(policy -> assertThat(policy.archivedAt()).isNotNull());
    }

    @Test
    @DisplayName("정책이 살아 있는 동안 도착한 빠진 횟수와 감시 결과는 그 정책에 반영된다")
    void resultsApplyWhileThePolicyLives() throws InterruptedException {
        ripen();
        decide();
        analyze();
        Exchange answered = handedOff.getLast();
        analyzer.answer("company", DEPARTMENT, 0.9);

        // 다시 보기가 붙으면 결정 버전이 올라 그 전 응답의 보고는 버려지므로 보고를 먼저 넣는다.
        reportLate(answered);
        watchLate(answered);
        watchLate(answered);

        assertThat(field("company").skippedAlone()).isEqualTo(1);
        assertThat(field("company").reviewAnswer().key()).isEqualTo(DEPARTMENT);
    }

    @Test
    @DisplayName("삭제 전에 응답한 요청의 감시 결과와 빠진 횟수가 삭제 뒤에 도착하면 버려지고 지운 정책이 되살아나지 않는다")
    void lateResultsAfterDeletionAreDropped() throws InterruptedException {
        ripen();
        decide();
        analyze();
        Exchange answeredBeforeDeletion = handedOff.getLast();
        SitePolicy beforeDeletion = scenario.store().activePolicy(SITE).orElseThrow();
        scenario.deletion().delete(SITE);
        analyzer.answer("company", DEPARTMENT, 0.9);
        int askedBefore = analyzer.wholeRequests();

        watchLate(answeredBeforeDeletion);
        watchLate(answeredBeforeDeletion);
        reportLate(answeredBeforeDeletion);

        // 지운 정책에 맞출 것이 없으므로 AI를 다시 부르지도 않는다.
        assertThat(analyzer.wholeRequests()).isEqualTo(askedBefore);
        assertThat(scenario.store().activePolicy(SITE)).isEmpty();
        assertThat(scenario.store().allPolicies()).singleElement().satisfies(archived -> {
            assertThat(archived.archivedAt()).isNotNull();
            assertThat(archived.fields()).isEqualTo(beforeDeletion.fields());
        });
        scenario.copy().refresh();
        assertThat(scenario.copy().lookUp(FORM).decidedCandidateIds()).isEmpty();
        assertThat(keyOf(analyze(), "company")).isEqualTo(DEPARTMENT);
    }

    @Test
    @DisplayName("지운 뒤 다시 모아 확인한 정책에 지우기 전 요청의 감시 결과가 섞이지 않는다")
    void lateResultsDoNotTouchTheNextGeneration() throws InterruptedException {
        ripen();
        decide();
        analyze();
        Exchange answeredBeforeDeletion = handedOff.getLast();
        long versionBeforeDeletion = scenario.store().activePolicy(SITE).orElseThrow().version();
        scenario.deletion().delete(SITE);
        ripen();
        decide();
        analyzer.answer("company", DEPARTMENT, 0.9);

        // 다시 모으는 데 이틀이 걸려 지우기 전 응답의 실행 보고는 1시간 기억이 먼저 끝난다. 남는 길은 감시 결과뿐이다.
        watchLate(answeredBeforeDeletion);
        watchLate(answeredBeforeDeletion);

        // 새 정책의 결정 버전은 지우기 전과 같아 세대로만 가려진다.
        SitePolicy next = scenario.store().activePolicy(SITE).orElseThrow();
        assertThat(next.generation()).isEqualTo(2);
        assertThat(next.version()).isEqualTo(versionBeforeDeletion);
        assertThat(next.fields()).allSatisfy(field -> {
            assertThat(field.mismatches()).isZero();
            assertThat(field.reviewAnswer()).isNull();
        });
        assertThat(waiting()).isEmpty();
    }

    @Test
    @DisplayName("정책 사본의 주기 갱신이 확인이나 삭제와 겹쳐도 확인한 정책이 사라지지 않고 지운 정책이 다시 응답에 나가지 않는다")
    void refreshOverlappingDecisionAndDeletion() throws InterruptedException {
        ripen();

        scenario.store().beforeNextPolicyWrite(() -> scenario.copy().refresh());
        decide();
        assertThat(keyOf(analyze(), "company")).isEqualTo(COMPANY);
        scenario.copy().refresh();
        assertThat(keyOf(analyze(), "company")).isEqualTo(COMPANY);
        assertThat(analyzer.partialRequests()).last().isEqualTo(Set.of("unnamed"));

        analyzer.answer("company", DEPARTMENT, 0.9);
        scenario.store().beforeNextPolicyWrite(() -> scenario.copy().refresh());
        scenario.deletion().delete(SITE);
        assertThat(keyOf(analyze(), "company")).isEqualTo(DEPARTMENT);
        scenario.copy().refresh();
        assertThat(keyOf(analyze(), "company")).isEqualTo(DEPARTMENT);
    }

    @Test
    @DisplayName("저장소가 막힌 채 시작하면 칸 매칭은 AI의 답으로 응답하고 검토 흐름만 멈췄다가, 저장소가 돌아온 뒤 갱신 한 번으로 정책을 되찾는다")
    void startsWithTheStoreDownAndRecovers() throws InterruptedException {
        ReviewScenario down = ReviewScenario.notLoaded();
        GenericFieldsService whileDown = service(down);
        try {
            // 앞서 확인해 둔 정책이 저장소에 있다. 정책은 회사명을 통과시켰고 지금 AI는 다른 답을 낸다.
            down.store().insert(approvedCompany());
            analyzer.answer("company", DEPARTMENT, 0.9);
            down.store().unavailable(true);
            assertThatThrownBy(() -> down.copy().refresh()).isInstanceOf(DataAccessException.class);

            assertThat(keyOf(whileDown.analyze(FORM), "company")).isEqualTo(DEPARTMENT);
            down.drain();
            down.store().unavailable(false);
            assertThat(down.store().allObservations()).isEmpty();
            assertThat(down.watch().calls()).isZero();
            assertThatThrownBy(() -> down.sheets().sheets()).isInstanceOf(ReviewException.class)
                .satisfies(thrown -> assertThat(((ReviewException) thrown).reason())
                    .isEqualTo(ReviewException.Reason.NOT_LOADED));

            // 60초마다 도는 갱신이 하는 일이다. 그때부터 정책이 답하고 기록과 검토 API가 돈다.
            down.copy().refresh();
            assertThat(keyOf(whileDown.analyze(FORM), "company")).isEqualTo(COMPANY);
            down.drain();
            assertThat(down.store().activeObservation(SITE).orElseThrow().requests()).isEqualTo(1);
            assertThat(down.sheets().policies().policies()).hasSize(1);

            // 정책을 올린 뒤에 저장소가 멈추면 메모리에 있는 정책으로 계속 답한다.
            down.store().unavailable(true);
            assertThatThrownBy(() -> down.copy().refresh()).isInstanceOf(DataAccessException.class);
            assertThat(keyOf(whileDown.analyze(FORM), "company")).isEqualTo(COMPANY);
            down.store().unavailable(false);
        }
        finally {
            down.close();
        }
    }

    @Test
    @DisplayName("평가 실행은 정책이 있는 사이트에서 두 번 돌려도 정책의 답을 쓰지 않고 관측과 감시를 남기지 않는다")
    void evaluationRunsLeaveNoTrace() throws InterruptedException {
        ripen();
        decide();
        long requestsBefore = scenario.store().activeObservation(SITE).orElseThrow().requests();
        int askedBefore = analyzer.wholeRequests();
        analyzer.answer("company", DEPARTMENT, 0.9);
        GenericFieldsService evaluation = GenericFieldsService.withoutPolicies(Optional.of(analyzer), router(),
            new FieldInteractionPolicy(), new ProfileFields());

        GenericFieldsResponse first = evaluation.analyze(FORM);
        GenericFieldsResponse second = evaluation.analyze(FORM);
        scenario.drain();

        assertThat(keyOf(first, "company")).isEqualTo(DEPARTMENT);
        assertThat(keyOf(second, "company")).isEqualTo(DEPARTMENT);
        assertThat(analyzer.wholeRequests()).isEqualTo(askedBefore + 2);
        assertThat(scenario.store().activeObservation(SITE).orElseThrow().requests()).isEqualTo(requestsBefore);
        assertThat(scenario.watch().calls()).isZero();
        assertThat(handedOff).hasSize((int) requestsBefore);
    }

    /** 칸 매칭 서비스가 사이트 정책을 읽고 관측을 넘기도록 실제 부품을 잇는다. 넘긴 것은 따로 적어 둔다. */
    private GenericFieldsService service(ReviewScenario parts) {
        FieldObservations observations = exchange -> {
            handedOff.add(exchange);
            parts.recorder().handOff(exchange);
        };
        return new GenericFieldsService(Optional.of(analyzer), router(), new FieldInteractionPolicy(),
            new ProfileFields(), Optional.of(parts.copy()), Optional.of(observations));
    }

    /** 회사명 한 칸을 통과시킨 첫 세대의 정책. */
    private static SitePolicy approvedCompany() {
        ReviewAnswer company = ReviewAnswer.of(COMPANY, null, null);
        PolicyField approved = PolicyField.decided(SIGNATURE.get("company"), Decision.APPROVED, "company name",
            "career", "CAREER", "TEXT", company, 0.91, company);
        return SitePolicy.decide(SITE, HOST, 1, "2030-01-03", List.of(approved));
    }

    private static FormAnalysisRouter router() {
        return TestRouters.router((host, path) -> new CompanyFormPolicyProvider.NotRegistered());
    }

    /** 요청 하나를 보내고 응답 뒤의 기록과 감시가 끝나기를 기다린다. */
    private GenericFieldsResponse analyze() throws InterruptedException {
        GenericFieldsResponse response = service.analyze(FORM);
        scenario.drain();
        return response;
    }

    /** 요청 3건을 이틀에 걸쳐 보내 검토 대기로 만든다. */
    private void ripen() throws InterruptedException {
        analyze();
        analyze();
        scenario.nextDay();
        analyze();
    }

    /** 검토 대기 장을 그대로 확인한다. 적은 칸은 체크를 풀어 뺀다. */
    private ReviewDecisionResponse decide(String... excludedCandidateIds) {
        List<String> excluded = Arrays.stream(excludedCandidateIds).map(SIGNATURE::get).toList();
        String revision = scenario.sheets().sheet(SITE).revision();
        return scenario.decisions().decide(SITE, new ReviewDecisionRequest(revision, excluded));
    }

    private List<Sheet> waiting() {
        return scenario.sheets().sheets().sheets();
    }

    private List<Row> rows() {
        return scenario.sheets().sheet(SITE).sections().stream().flatMap(section -> section.fields().stream()).toList();
    }

    private PolicyField field(String candidateId) {
        return scenario.store().activePolicy(SITE).orElseThrow().fields().stream()
            .filter(field -> field.signature().equals(SIGNATURE.get(candidateId)))
            .findFirst()
            .orElseThrow();
    }

    private static String keyOf(GenericFieldsResponse response, String candidateId) {
        return response.fields().stream()
            .filter(field -> field.candidateId().equals(candidateId))
            .findFirst()
            .orElseThrow()
            .profileFieldKey();
    }

    /** 늦게 도착한 감시 차례. 차례를 새로 세어 반드시 견주게 한다. */
    private void watchLate(Exchange exchange) {
        new PolicyWatch(scenario.store(), scenario.copy(), new WatchTurns()).watch(exchange);
    }

    /** 늦게 도착한 실행 결과 보고. 회사명만 검토에서 빠지고 나머지는 쓰였다. */
    private void reportLate(Exchange exchange) throws InterruptedException {
        String snapshotId = exchange.request().snapshotId();
        Map<String, ClientState> reviewed = new LinkedHashMap<>();
        EVERY_FIELD.forEach(id -> reviewed.put(id, new ClientState(true, false, false, false, Reason.NOT_APPROVED)));
        Map<String, ClientState> written = new LinkedHashMap<>();
        EVERY_FIELD.stream().filter(id -> !id.equals("company"))
            .forEach(id -> written.put(id, new ClientState(true, true, true, true, null)));
        scenario.ledger().reported("run-late", List.of(
            new Report("event-1", snapshotId, reviewed, null),
            new Report("event-2", snapshotId, written, null),
            new Report("event-3", snapshotId, Map.of(), Status.COMPLETED)));
        scenario.drain();
    }
}
