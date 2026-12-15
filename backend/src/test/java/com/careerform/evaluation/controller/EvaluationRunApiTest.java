package com.careerform.evaluation.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import com.careerform.evaluation.EvaluationTestData;
import com.careerform.evaluation.service.DatasetLoader;
import com.careerform.evaluation.service.PromptCatalog;
import com.careerform.evaluation.service.CallExecutor;
import com.careerform.evaluation.domain.EvaluationSettings;
import com.careerform.evaluation.service.EvaluationWorker;
import com.careerform.evaluation.repository.InMemoryResultStore;
import com.careerform.evaluation.repository.InMemoryRunStore;
import com.careerform.evaluation.repository.InMemoryScoringStore;
import com.careerform.evaluation.service.RescoringService;
import com.careerform.evaluation.service.RunDeletionService;
import com.careerform.evaluation.service.RunService;
import com.careerform.quality.filter.QualityApiFilters;
import com.careerform.quality.service.QualityAccess;
import com.careerform.quality.filter.QualityApiFilter;
import tools.jackson.databind.json.JsonMapper;
import com.careerform.quality.domain.QualitySession;
import com.careerform.quality.repository.QualitySessionStore;

@DisplayName("평가 실행 API와 품질 비밀번호 경계")
class EvaluationRunApiTest {

    private static final Instant NOW = Instant.parse("2026-10-30T03:00:00Z");
    private static final String HASH = "pbkdf2-sha256$600000$cXVhbGl0eS10ZXN0LXNhbHQ=$/lpJNQ22MGBxyHPYyp6YAZCUPj5Wxy6qAUnA421bHCk=";
    private static final String PASSWORD = "Basic " + Base64.getEncoder()
        .encodeToString("quality:synthetic-only".getBytes(StandardCharsets.UTF_8));
    private static final String REQUEST = """
        {"datasetId": "synthetic", "datasetVersion": 1, "split": "tuning", "repetitions": 1,
         "promptVersion": "v1", "overrides": {}}""";

    private final Map<String, QualitySession> sessions = new HashMap<>();
    private final QualityAccess access = new QualityAccess(Clock.fixed(NOW, ZoneOffset.UTC), HASH, "",
        new QualitySessionStore() {
            public Optional<QualitySession> find(String id) { return Optional.ofNullable(sessions.get(id)); }
            public void save(QualitySession session) { sessions.put(session.id(), session); }
            public void delete(String id) { sessions.remove(id); }
        });
    private final InMemoryRunStore runs = new InMemoryRunStore();
    private final InMemoryResultStore results = new InMemoryResultStore();
    private final DatasetLoader datasets = EvaluationTestData.syntheticLoader();
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final RunService service = new RunService(runs, datasets, new PromptCatalog(),
        List.of(EvaluationTestData.PROMPT), EvaluationTestData.PROVIDERS, new EvaluationSettings(100, 20, "test",
            Map.of("field-batch-size", 5)), clock);
    private final EvaluationWorker worker = new EvaluationWorker(runs, results, datasets,
        new CallExecutor((kind, request, settings) -> EvaluationTestData.correctResponse(kind)), new PromptCatalog(),
        List.of(EvaluationTestData.PROMPT), EvaluationTestData.PROVIDERS, 100, clock, "worker", Duration.ofMinutes(5));
    private final MockMvc mvc = mvc(true);

    private MockMvc mvc(boolean recordDeleteEnabled) {
        return MockMvcBuilders.standaloneSetup(new EvaluationRunController(service, runs, results,
                new RescoringService(runs, results, new InMemoryScoringStore(), datasets::load, clock),
                new DatasetLoader(DatasetLoader.classpath(getClass().getClassLoader())),
                DatasetLoader.classpath(getClass().getClassLoader()), EvaluationTestData.PROVIDERS,
                new RunDeletionService(runs, results, new InMemoryScoringStore()),
                new EvaluationSettings(100, 20, "test", Map.of()), recordDeleteEnabled))
            .addFilters(QualityApiFilters.of(access)).build();
    }

    @Test
    @DisplayName("비밀번호가 없으면 실행 등록과 조회 모두 401이다")
    void requiresQualityPassword() throws Exception {
        mvc.perform(post("/api/v1/evaluations/runs").contentType(MediaType.APPLICATION_JSON).content(REQUEST))
            .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/evaluations/runs")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("등록하면 202와 실행 ID를 돌려주고, 진행 중 중복 등록은 409와 기존 실행 ID다")
    void registersAndRejectsDuplicate() throws Exception {
        String runId = runId(register().andExpect(status().isAccepted()).andExpect(jsonPath("$.status").value("QUEUED")));

        register().andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("RUN_ACTIVE"))
            .andExpect(jsonPath("$.activeRunId").value(runId))
            .andExpect(jsonPath("$.sameFingerprint").value(true));
        authorized(post("/api/v1/evaluations/runs").contentType(MediaType.APPLICATION_JSON)
                .content(REQUEST.replace("tuning", "holdout")))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("UNKNOWN_SPLIT"));
    }

    @Test
    @DisplayName("공급자 목록은 고를 수 있는 공급자와 모델(첫 모델이 기본값)을 돌려주고, 등록 본문에서 공급자를 고를 수 있다")
    void listsAndSelectsProviders() throws Exception {
        authorized(get("/api/v1/evaluations/providers")).andExpect(status().isOk())
            .andExpect(jsonPath("$[0].provider").value("jev"))
            .andExpect(jsonPath("$[0].defaultModel").value("jev-latest"))
            .andExpect(jsonPath("$[0].models[0]").value("jev-latest"));
        mvc.perform(get("/api/v1/evaluations/providers")).andExpect(status().isUnauthorized());
        authorized(post("/api/v1/evaluations/runs").contentType(MediaType.APPLICATION_JSON)
                .content(REQUEST.replace("\"overrides\": {}", "\"overrides\": {}, \"provider\": \"gemma\"")))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("UNKNOWN_PROVIDER"));
        authorized(post("/api/v1/evaluations/runs").contentType(MediaType.APPLICATION_JSON)
                .content(REQUEST.replace("\"overrides\": {}", "\"overrides\": {}, \"provider\": \"jev\", \"model\": \"gpt-6-luna\"")))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("UNKNOWN_MODEL"));
        String runId = runId(authorized(post("/api/v1/evaluations/runs").contentType(MediaType.APPLICATION_JSON)
                .content(REQUEST.replace("\"overrides\": {}", "\"overrides\": {}, \"provider\": \"jev\", \"model\": \"jev-latest\"")))
            .andExpect(status().isAccepted()));
        authorized(get("/api/v1/evaluations/runs/" + runId)).andExpect(jsonPath("$.run.versions.provider").value("jev"))
            .andExpect(jsonPath("$.run.versions.model").value("jev-latest"));
    }

    @Test
    @DisplayName("여러 모델을 고르면 비교 ID와 모델별 실행 ID를 돌려주고, 비교 조회는 모델별 실행과 보고를 등록 순서로 보여 준다")
    void registersAndShowsComparison() throws Exception {
        var registered = authorized(post("/api/v1/evaluations/runs").contentType(MediaType.APPLICATION_JSON)
                .content(REQUEST.replace("\"overrides\": {}",
                    "\"overrides\": {}, \"targets\": [{\"provider\": \"jev\", \"model\": \"jev-latest\"}]")))
            .andExpect(status().isAccepted())
            .andExpect(jsonPath("$.comparisonId").isNotEmpty())
            .andExpect(jsonPath("$.runIds.length()").value(1));
        String comparisonId = JsonMapper.builder().build().readTree(registered.andReturn().getResponse()
            .getContentAsString()).path("comparisonId").asString();
        worker.runOnce();

        authorized(get("/api/v1/evaluations/comparisons/" + comparisonId)).andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].run.comparisonId").value(comparisonId))
            .andExpect(jsonPath("$[0].run.status").value("COMPLETED"))
            .andExpect(jsonPath("$[0].report.quality.accuracy").value(1.0));
        authorized(get("/api/v1/evaluations/comparisons/missing")).andExpect(status().isNotFound());
        authorized(post("/api/v1/evaluations/runs").contentType(MediaType.APPLICATION_JSON)
                .content(REQUEST.replace("\"overrides\": {}", "\"overrides\": {}, \"targets\": []")))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_TARGETS"));
    }

    @Test
    @DisplayName("진행 조회는 실행 전 측정 불가, 실행 뒤 최종 정확도와 호출별 결과를 보여 준다")
    void reportsProgressAndFinalResults() throws Exception {
        String runId = runId(register());
        authorized(get("/api/v1/evaluations/runs/" + runId)).andExpect(status().isOk())
            .andExpect(jsonPath("$.run.status").value("QUEUED"))
            .andExpect(jsonPath("$.run.requestedBy").value("tester"))
            .andExpect(jsonPath("$.report.quality.accuracy").doesNotExist());

        worker.runOnce();

        authorized(get("/api/v1/evaluations/runs/" + runId)).andExpect(status().isOk())
            .andExpect(jsonPath("$.run.status").value("COMPLETED"))
            .andExpect(jsonPath("$.run.processedCalls").value(2))
            .andExpect(jsonPath("$.report.quality.accuracy").value(1.0))
            .andExpect(jsonPath("$.report.quality.mappingAccuracy").value(1.0));
        authorized(get("/api/v1/evaluations/runs/" + runId + "/results")).andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(2))
            .andExpect(jsonPath("$[0].kind").value("SECTION_CLASSIFY"));
        authorized(get("/api/v1/evaluations/runs")).andExpect(jsonPath("$[0].run.id").value(runId));
    }

    @Test
    @DisplayName("항목별 답 조회는 실행이 없으면 404, 실행 때의 데이터셋을 찾지 못하면 빈 목록이다")
    void listsItemAnswers() throws Exception {
        String runId = runId(register());
        worker.runOnce();

        authorized(get("/api/v1/evaluations/runs/" + runId + "/items")).andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(0));
        authorized(get("/api/v1/evaluations/runs/missing/items")).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("기록 삭제는 진행 중이면 409, 끝난 뒤에는 실행과 결과를 지우고 이후 조회는 404다")
    void deletesFinishedRecord() throws Exception {
        String runId = runId(register());
        authorized(delete("/api/v1/evaluations/records/" + runId)).andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("RUN_ACTIVE"));

        worker.runOnce();

        authorized(delete("/api/v1/evaluations/records/" + runId)).andExpect(status().isOk())
            .andExpect(jsonPath("$.runIds[0]").value(runId)).andExpect(jsonPath("$.results").value(2));
        authorized(get("/api/v1/evaluations/runs/" + runId)).andExpect(status().isNotFound());
        authorized(delete("/api/v1/evaluations/records/" + runId)).andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/evaluations/records/" + runId)).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("함께 쓰는 서버(개발서버)는 로그인 비밀번호를 다시 받아 확인한 뒤에만 지우고, 화면에 비밀번호가 필요하다고 알린다")
    void sharedServersDeleteOnlyAfterThePasswordIsEnteredAgain() throws Exception {
        String runId = runId(register());
        worker.runOnce();
        MockMvc shared = mvc(false);
        java.util.function.Function<String, String> confirm = password -> Base64.getEncoder()
            .encodeToString(password.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        String entered = new String(Base64.getDecoder().decode(PASSWORD.substring(6)), java.nio.charset.StandardCharsets.UTF_8)
            .substring("quality:".length());

        shared.perform(delete("/api/v1/evaluations/records/" + runId).header("Authorization", PASSWORD))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("PASSWORD_REQUIRED"));
        shared.perform(delete("/api/v1/evaluations/records/" + runId).header("Authorization", PASSWORD)
                .header("X-Evaluation-Delete-Password", confirm.apply(entered + "x")))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("PASSWORD_MISMATCH"));
        shared.perform(delete("/api/v1/evaluations/records/" + runId).header("Authorization", PASSWORD)
                .header("X-Evaluation-Delete-Password", "not base64 !!"))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("PASSWORD_MISMATCH"));
        authorized(get("/api/v1/evaluations/runs/" + runId)).andExpect(status().isOk());

        shared.perform(delete("/api/v1/evaluations/records/" + runId).header("Authorization", PASSWORD)
                .header("X-Evaluation-Delete-Password", confirm.apply(entered)))
            .andExpect(status().isOk()).andExpect(jsonPath("$.runIds[0]").value(runId));
        authorized(get("/api/v1/evaluations/runs/" + runId)).andExpect(status().isNotFound());

        shared.perform(get("/api/v1/evaluations/capabilities").header("Authorization", PASSWORD))
            .andExpect(jsonPath("$.recordDelete").value(true)).andExpect(jsonPath("$.recordDeletePassword").value(true));
        // 로컬 실행기는 비밀번호를 다시 묻지 않는다.
        authorized(get("/api/v1/evaluations/capabilities")).andExpect(jsonPath("$.recordDelete").value(true))
            .andExpect(jsonPath("$.recordDeletePassword").value(false))
            // 기준 기록의 표시 순서는 저장소 파일 순서다.
            .andExpect(jsonPath("$.baselineOrder[0]").value("initial-openai"))
            .andExpect(jsonPath("$.baselineOrder[1]").value("token-limit"))
            .andExpect(jsonPath("$.baselineOrder[2]").value("current"));
    }

    @Test
    @DisplayName("데이터셋 목록 파일을 비밀번호 뒤에서 내주고 없는 데이터셋은 404다")
    void servesDatasetCatalog() throws Exception {
        authorized(get("/api/v1/evaluations/datasets/generic-matching/catalog")).andExpect(status().isOk())
            .andExpect(jsonPath("$.currentVersion").isNumber())
            .andExpect(jsonPath("$.sites.nhn-careers.name").isNotEmpty());
        authorized(get("/api/v1/evaluations/datasets/missing/catalog")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/evaluations/datasets/generic-matching/catalog")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("재채점은 호출할 때마다 새 기록을 추가하고 이전 기록을 남긴다")
    void rescoringKeepsHistory() throws Exception {
        String runId = runId(register());
        worker.runOnce();

        authorized(post("/api/v1/evaluations/runs/" + runId + "/scorings")).andExpect(status().isCreated())
            .andExpect(jsonPath("$.aggregate.accuracy").value(1.0));
        authorized(post("/api/v1/evaluations/runs/" + runId + "/scorings")).andExpect(status().isCreated());

        authorized(get("/api/v1/evaluations/runs/" + runId + "/scorings")).andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    @DisplayName("대기 중 취소는 CANCELLED이고, 없는 실행과 없는 프롬프트는 404다")
    void cancelAndNotFound() throws Exception {
        String runId = runId(register());

        authorized(post("/api/v1/evaluations/runs/" + runId + "/cancel")).andExpect(status().isOk())
            .andExpect(jsonPath("$.run.status").value("CANCELLED"));
        authorized(get("/api/v1/evaluations/runs/missing")).andExpect(status().isNotFound());
        authorized(get("/api/v1/evaluations/prompts/missing")).andExpect(status().isNotFound());
        String digest = runs.find(runId).orElseThrow().versions().promptDigest();
        authorized(get("/api/v1/evaluations/prompts/" + digest)).andExpect(status().isOk())
            .andExpect(jsonPath("$.parts['p/instructions']").value("Map {questionId}."));
    }

    @Test
    @DisplayName("데이터셋 화면 정보는 저장소 데이터셋의 화면 칸 목록, 준비 동작, 검토 상태, 합성 프로필을 보여 준다")
    void showsRepositoryDataset() throws Exception {
        authorized(get("/api/v1/evaluations/datasets/generic-matching/v1")).andExpect(status().isOk())
            .andExpect(jsonPath("$.usable").value(true))
            .andExpect(jsonPath("$.cases.length()").value(3))
            .andExpect(jsonPath("$.cases[0].split").value("tuning"))
            .andExpect(jsonPath("$.cases[0].review.preparationTruth").value("HUMAN_REVIEWED"))
            .andExpect(jsonPath("$.cases[0].actions[0]").value("ROW_KIND_OPTION:HIGH_SCHOOL"))
            .andExpect(jsonPath("$.cases[0].sections[0].fields[0].label").value("영문 성 (Last Name)"))
            .andExpect(jsonPath("$.profiles['synthetic-01-basic'].personal.koreanGivenName").value("가온"));
        authorized(get("/api/v1/evaluations/datasets/missing/v1")).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("프롬프트 버전 이력은 실행이 쓴 프롬프트 지문마다 공급자, 처음 쓴 시각, 실행 이름을 처음 쓴 순서로 준다")
    void listsPromptHistory() throws Exception {
        register().andExpect(status().isAccepted());

        authorized(get("/api/v1/evaluations/prompts")).andExpect(status().isOk())
            .andExpect(jsonPath("$[0].digest").isString())
            .andExpect(jsonPath("$[0].provider").value("jev"))
            .andExpect(jsonPath("$[0].firstUsedAt").value(NOW.toString()))
            .andExpect(jsonPath("$[0].names[0]").value("v1"))
            .andExpect(jsonPath("$[0].runs").value(1));
    }

    private ResultActions register() throws Exception {
        return authorized(post("/api/v1/evaluations/runs").contentType(MediaType.APPLICATION_JSON).content(REQUEST)
            .header("X-Evaluation-Requester", "tester"));
    }

    private ResultActions authorized(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request)
        throws Exception {
        return mvc.perform(request.header("Authorization", PASSWORD));
    }

    private static String runId(ResultActions result) throws Exception {
        return JsonMapper.builder().build().readTree(result.andReturn().getResponse().getContentAsString())
            .path("runId").asString();
    }
}
