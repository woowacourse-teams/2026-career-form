package com.careerform.quality.controller;

import static com.careerform.quality.service.review.ReviewScenario.FORM;
import static com.careerform.quality.service.review.ReviewScenario.SITE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.mockito.Mockito;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import tools.jackson.databind.ObjectMapper;

import com.careerform.quality.QualityCollectionService;
import com.careerform.quality.QualityCollectionService.Report;
import com.careerform.quality.QualityTestRuntime;
import com.careerform.quality.domain.QualityExecution.ClientState;
import com.careerform.quality.domain.QualityExecution.Reason;
import com.careerform.quality.domain.QualityExecution.Status;
import com.careerform.quality.domain.QualityRecord;
import com.careerform.quality.dto.request.QualityRegistrationRequest;
import com.careerform.quality.dto.request.ReviewDecisionRequest;
import com.careerform.quality.filter.QualityApiFilters;
import com.careerform.quality.repository.QualitySessionStore;
import com.careerform.quality.repository.QualityStore;
import com.careerform.quality.service.QualityAccess;
import com.careerform.quality.service.QualityAsyncService;
import com.careerform.quality.service.QualityRegistration.Credentials;
import com.careerform.quality.service.review.ExecutionReports;
import com.careerform.quality.service.review.ReviewScenario;

@DisplayName("실행 결과 보고 수신과 이 칸만 빠진 횟수")
class ExecutionSkipReportHttpTest {

    private static final String SNAPSHOT = FORM.snapshotId();

    @RegisterExtension
    final QualityTestRuntime runtime = new QualityTestRuntime();

    private final ReviewScenario scenario = ReviewScenario.loaded().ripen();
    private final ObjectMapper mapper = new ObjectMapper();
    private final Map<String, QualityRecord> records = new ConcurrentHashMap<>();
    private final QualityStore store = new QualityStore() {
        @Override
        public boolean insert(QualityRecord record) {
            return records.putIfAbsent(record.id(), record) == null;
        }

        @Override
        public Optional<QualityRecord> find(String id, Instant now) {
            return Optional.ofNullable(records.get(id));
        }

        @Override
        public boolean replace(QualityRecord previous, QualityRecord next) {
            return records.replace(previous.id(), previous, next);
        }

        @Override
        public List<QualityRecord> list(Query query, Instant now) {
            return List.copyOf(records.values());
        }
    };

    private MockMvc mvc;
    private Credentials run;

    @BeforeEach
    void acceptReports() {
        QualityCollectionService collector = new QualityCollectionService(store, Clock.systemUTC(), "test", "build");
        QualityAccess access = new QualityAccess(Clock.systemUTC(), "", "", Mockito.mock(QualitySessionStore.class));
        QualityAsyncService service = runtime.service(collector, null);
        ExecutionReports reports = new ExecutionReports(service, scenario.ledger());
        mvc = MockMvcBuilders.standaloneSetup(new QualityReportingController(service, reports))
            .addFilters(QualityApiFilters.of(access))
            .build();
        run = service.register(new QualityRegistrationRequest("a".repeat(32), "b".repeat(64)));
        scenario.decisions().decide(SITE,
            new ReviewDecisionRequest(scenario.sheets().sheet(SITE).revision(), List.of()));
        scenario.handOff(scenario.decided().build());
    }

    @AfterEach
    void stop() {
        scenario.close();
    }

    @Test
    @DisplayName("보고를 받은 직후에 센다. 범용 칸 매칭의 스냅숏은 quality에 등록되지 않지만 그 등록을 기다리지 않는다")
    void countsRightAfterTheReportIsAccepted() throws Exception {
        mvc.perform(post(endpoint()).contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Bearer " + run.token())
                .content(finishedRunLeavingOutCompany()))
            .andExpect(status().isAccepted());
        scenario.drain();

        assertThat(skippedAlone()).isEqualTo(1);
    }

    @Test
    @DisplayName("그 실행의 토큰이 아닌 보고는 받지 않고 세지도 않는다")
    void reportWithAnotherTokenIsNotCounted() throws Exception {
        mvc.perform(post(endpoint()).contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Bearer " + "f".repeat(64))
                .content(finishedRunLeavingOutCompany()))
            .andExpect(status().isUnauthorized());
        scenario.drain();
        long afterRejected = skippedAlone();

        mvc.perform(post(endpoint()).contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Bearer " + run.token())
                .content(finishedRunLeavingOutCompany()))
            .andExpect(status().isAccepted());
        scenario.drain();

        // 거절한 보고는 대응표도 건드리지 않아, 뒤에 온 올바른 보고가 그대로 세어진다.
        assertThat(afterRejected).isZero();
        assertThat(skippedAlone()).isEqualTo(1);
    }

    private String endpoint() {
        return "/api/v1/quality/executions/" + run.runId() + "/report";
    }

    /** 검토 계획, 회사명만 빼고 쓴 결과, 실행 완료를 한 번에 보내는 보고. */
    private String finishedRunLeavingOutCompany() {
        Map<String, ClientState> reviewed = new LinkedHashMap<>();
        Map<String, ClientState> written = new LinkedHashMap<>();
        for (String id : List.of("company", "department", "unnamed", "position", "name", "birth")) {
            reviewed.put(id, new ClientState(true, false, false, false, Reason.NOT_APPROVED));
        }
        for (String id : List.of("department", "unnamed", "name", "birth")) {
            written.put(id, new ClientState(true, true, true, true, null));
        }
        return mapper.writeValueAsString(Map.of("reports", List.of(
            new Report("event-1", SNAPSHOT, reviewed, null),
            new Report("event-2", SNAPSHOT, written, null),
            new Report("event-3", SNAPSHOT, Map.of(), Status.COMPLETED))));
    }

    private long skippedAlone() {
        return scenario.store().activePolicy(SITE).orElseThrow().skippedAlone();
    }
}
