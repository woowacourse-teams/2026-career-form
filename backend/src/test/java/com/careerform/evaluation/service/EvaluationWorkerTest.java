package com.careerform.evaluation.service;

import com.careerform.evaluation.EvaluationTestData;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Function;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import com.careerform.evaluation.domain.EvaluationSettings;
import com.careerform.evaluation.domain.CallResultRecord;
import com.careerform.evaluation.domain.CallTarget;
import com.careerform.evaluation.domain.EvaluationRun;
import com.careerform.evaluation.domain.ExecutedCall;
import com.careerform.evaluation.domain.RunStatus;
import com.careerform.evaluation.dto.request.RunRequest;
import com.careerform.evaluation.domain.CallKind;
import com.careerform.evaluation.domain.FailureKind;
import com.careerform.evaluation.repository.InMemoryResultStore;
import com.careerform.evaluation.repository.InMemoryRunStore;
import com.careerform.ai.model.PromptSource;
import com.careerform.ai.observation.ModelCallRecording;
import com.careerform.ai.observation.ModelCallRecording.Attempt;
import com.careerform.ai.observation.ModelCallRecording.Outcome;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@DisplayName("평가 실행 작업자")
class EvaluationWorkerTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Instant NOW = Instant.parse("2026-10-30T03:00:00Z");
    private static final PromptSource PROMPT = new PromptSource() {
        @Override public String promptSourceId() { return "p"; }
        @Override public Map<String, String> promptParts() { return Map.of("instructions", "Map {questionId}."); }
    };

    private final InMemoryRunStore runs = new InMemoryRunStore();
    private final InMemoryResultStore results = new InMemoryResultStore();
    private final List<String> executed = new ArrayList<>();

    @Test
    @DisplayName("사례의 호출을 반복마다 기록 순서대로 실행하고 호출별 결과를 저장한다")
    void executesInRecordedOrder() {
        EvaluationRun run = register(2);

        assertThat(worker(answerAll(), 100).runOnce()).isTrue();

        assertThat(executed).containsExactly("SECTION_CLASSIFY", "GENERIC_FIELDS", "SECTION_CLASSIFY", "GENERIC_FIELDS");
        EvaluationRun done = runs.find(run.id()).orElseThrow();
        assertThat(done.status()).isEqualTo(RunStatus.COMPLETED);
        assertThat(done.processedCalls()).isEqualTo(4);
        assertThat(results.list(run.id())).extracting(CallResultRecord::key)
            .containsExactly("1/a/1", "1/a/2", "2/a/1", "2/a/2");
        assertThat(results.list(run.id()).getFirst().attempts()).singleElement()
            .satisfies(attempt -> assertThat(attempt.inputTokens()).isEqualTo(10L));
        assertThat(worker(answerAll(), 100).runOnce()).isFalse();
    }

    @Test
    @DisplayName("중간 호출이 실패해도 다음 호출을 계속하고 끝나면 PARTIAL이다")
    void failedCallContinues() {
        EvaluationRun run = register(1);
        Function<CallKind, JsonNode> failingClassify = kind -> {
            if (kind == CallKind.SECTION_CLASSIFY) throw new IllegalStateException("down");
            return answerAll().apply(kind);
        };

        worker(failingClassify, 100).runOnce();

        assertThat(results.list(run.id())).extracting(CallResultRecord::failure)
            .containsExactly(FailureKind.API_ERROR, null);
        assertThat(runs.find(run.id()).orElseThrow().status()).isEqualTo(RunStatus.PARTIAL);
    }

    @Test
    @DisplayName("임대가 끝난 실행을 이어받으면 결과가 있는 호출은 다시 실행하지 않는다")
    void resumesWithoutRepeatingStoredCalls() {
        EvaluationRun run = register(1);
        runs.claim("crashed-worker", NOW.minusSeconds(600), Duration.ofMinutes(1));
        ExecutedCall first = new CallExecutor((kind, request, settings) -> answerAll().apply(kind))
            .execute(loader().load("synthetic", 1).cases().getFirst().calls().getFirst(), EvaluationTestData.target(Map.of()));
        results.append(CallResultRecord.of(run.id(), 1, "a", 1, first, NOW.minusSeconds(590)));

        assertThat(worker(answerAll(), 100).runOnce()).isTrue();

        assertThat(executed).containsExactly("GENERIC_FIELDS");
        assertThat(runs.find(run.id()).orElseThrow().status()).isEqualTo(RunStatus.COMPLETED);
    }

    @Test
    @DisplayName("취소 요청은 다음 호출 경계에서 CANCELLED로 끝내고 부분 결과를 남긴다")
    void cancelStopsAtNextCallBoundary() {
        EvaluationRun run = register(1);
        Function<CallKind, JsonNode> cancelAfterFirst = kind -> {
            runs.requestCancel(run.id());
            return answerAll().apply(kind);
        };

        worker(cancelAfterFirst, 100).runOnce();

        assertThat(executed).containsExactly("SECTION_CLASSIFY");
        assertThat(results.list(run.id())).hasSize(1);
        assertThat(runs.find(run.id()).orElseThrow().status()).isEqualTo(RunStatus.CANCELLED);
    }

    @Test
    @DisplayName("관측한 모델 호출 수가 실행 예산에 닿으면 멈추고 PARTIAL이다")
    void stopsAtModelCallBudget() {
        EvaluationRun run = register(2);

        worker(answerAll(), 2).runOnce();

        assertThat(executed).hasSize(2);
        assertThat(runs.find(run.id()).orElseThrow().status()).isEqualTo(RunStatus.PARTIAL);
    }

    @Test
    @DisplayName("비교 실행은 앞 모델 실행이 끝나면 다음 모델 실행을 이어서 처리하고 공급자·모델별로 호출을 보낸다")
    void processesComparisonRunsInOrder() {
        EvaluationProviders two = new EvaluationProviders(List.of(
            new EvaluationProviders.Provider("jev", List.of("jev-latest"), Map.of(), List.of(), model -> null),
            new EvaluationProviders.Provider("openai", List.of("gpt-6-luna"), Map.of(), List.of(), model -> null)));
        RunService.Registered registered = new RunService(runs, loader(), new PromptCatalog(), List.of(PROMPT), two,
            new EvaluationSettings(1000, 20, "test", Map.of("field-batch-size", 5)),
            Clock.fixed(NOW.minusSeconds(60), ZoneOffset.UTC))
            .registerAll(new RunRequest("synthetic", 1, "tuning", 1, "v1", Map.of(), null, null, List.of(
                new RunRequest.Target("jev", "jev-latest"), new RunRequest.Target("openai", "gpt-6-luna"))), "tester");
        List<String> targets = new ArrayList<>();
        CallExecutor recording = new CallExecutor((kind, request, target) -> {
            targets.add(target.provider() + "/" + target.model());
            return answerAll().apply(kind);
        });
        EvaluationWorker worker = new EvaluationWorker(runs, results, loader(), recording, new PromptCatalog(),
            List.of(PROMPT), two, 100, Clock.fixed(NOW, ZoneOffset.UTC), "worker", Duration.ofMinutes(5));

        assertThat(worker.runOnce()).isTrue();
        assertThat(worker.runOnce()).isTrue();
        assertThat(worker.runOnce()).isFalse();

        assertThat(registered.runs()).allSatisfy(run ->
            assertThat(runs.find(run.id()).orElseThrow().status()).isEqualTo(RunStatus.COMPLETED));
        assertThat(targets).containsExactly("jev/jev-latest", "jev/jev-latest", "openai/gpt-6-luna",
            "openai/gpt-6-luna");
    }

    @Test
    @DisplayName("등록 뒤 데이터셋이나 프롬프트가 바뀌었으면 실행하지 않고 FAILED다")
    void versionMismatchFails() {
        EvaluationRun run = register(1);
        PromptSource changed = new PromptSource() {
            @Override public String promptSourceId() { return "p"; }
            @Override public Map<String, String> promptParts() { return Map.of("instructions", "Changed."); }
        };

        new EvaluationWorker(runs, results, loader(), executor(answerAll()), new PromptCatalog(), List.of(changed), EvaluationTestData.PROVIDERS,
            100, Clock.fixed(NOW, ZoneOffset.UTC), "worker", Duration.ofMinutes(5)).runOnce();

        assertThat(executed).isEmpty();
        assertThat(runs.find(run.id()).orElseThrow().status()).isEqualTo(RunStatus.FAILED);
    }

    @Test
    @DisplayName("실행이 고른 공급자·모델이 이 서버에 없으면 모델을 호출하지 않고 FAILED로 끝낸다")
    void failsWhenProviderIsUnavailable() {
        EvaluationProviders withOpenAi = new EvaluationProviders(List.of(
            new EvaluationProviders.Provider("jev", List.of("jev-latest"), Map.of(), List.of(), model -> null),
            new EvaluationProviders.Provider("openai", List.of("gpt-6-luna"), Map.of(), List.of(), model -> null)));
        EvaluationRun run = new RunService(runs, loader(), new PromptCatalog(), List.of(PROMPT), withOpenAi,
            new EvaluationSettings(1000, 20, "test", Map.of("field-batch-size", 5)),
            Clock.fixed(NOW.minusSeconds(60), ZoneOffset.UTC))
            .register(new RunRequest("synthetic", 1, "tuning", 1, "v1", Map.of(), "openai", "gpt-6-luna"), "tester");
        worker(answerAll(), 100).runOnce();

        assertThat(runs.find(run.id()).orElseThrow().status()).isEqualTo(RunStatus.FAILED);
        assertThat(executed).isEmpty();
    }

    @Test
    @DisplayName("등록 뒤 공급자 설정(주소·키 이름 등)이 바뀌었으면 바뀐 대상으로 호출하지 않고 FAILED로 끝낸다")
    void failsWhenProviderSettingsChangedAfterRegistration() {
        EvaluationProviders atRegistration = new EvaluationProviders(List.of(
            new EvaluationProviders.Provider("jev", List.of("jev-latest"), Map.of(), List.of(), model -> null),
            new EvaluationProviders.Provider("deepseek", List.of("deepseek-chat"),
                Map.of("base-url", "https://api.deepseek.com/v1"), List.of(), model -> null)));
        EvaluationProviders atRun = new EvaluationProviders(List.of(
            new EvaluationProviders.Provider("jev", List.of("jev-latest"), Map.of(), List.of(), model -> null),
            new EvaluationProviders.Provider("deepseek", List.of("deepseek-chat"),
                Map.of("base-url", "https://other.example.com/v1"), List.of(), model -> null)));
        EvaluationRun run = new RunService(runs, loader(), new PromptCatalog(), List.of(PROMPT), atRegistration,
            new EvaluationSettings(1000, 20, "test", Map.of("field-batch-size", 5)),
            Clock.fixed(NOW.minusSeconds(60), ZoneOffset.UTC))
            .register(new RunRequest("synthetic", 1, "tuning", 1, "v1", Map.of(), "deepseek", "deepseek-chat"), "tester");

        new EvaluationWorker(runs, results, loader(), executor(answerAll()), new PromptCatalog(), List.of(PROMPT), atRun,
            100, Clock.fixed(NOW, ZoneOffset.UTC), "worker", Duration.ofMinutes(5)).runOnce();

        assertThat(runs.find(run.id()).orElseThrow().status()).isEqualTo(RunStatus.FAILED);
        assertThat(executed).isEmpty();
    }

    @Test
    @DisplayName("실행 설정을 제품 호출에 넘긴다")
    void passesRunSettings() {
        register(1);
        List<CallTarget> seen = new ArrayList<>();
        CallExecutor recording = new CallExecutor((kind, request, settings) -> {
            seen.add(settings);
            return answerAll().apply(kind);
        });

        new EvaluationWorker(runs, results, loader(), recording, new PromptCatalog(), List.of(PROMPT), EvaluationTestData.PROVIDERS, 100,
            Clock.fixed(NOW, ZoneOffset.UTC), "worker", Duration.ofMinutes(5)).runOnce();

        assertThat(seen).isNotEmpty().allSatisfy(target -> {
            assertThat(target.settings()).containsEntry("field-batch-size", "5");
            assertThat(target.provider()).isEqualTo("jev");
            assertThat(target.model()).isEqualTo("jev-latest");
        });
    }

    @Test
    @DisplayName("모델이 섹션을 다르게 분류하면 그 섹션의 칸만 모델의 답으로 다시 물어, 실제 흐름의 답으로 따로 저장한다")
    void asksFieldsAgainOnlyForMisclassifiedSections() {
        DatasetLoader loader = loader("""
            {"schemaVersion": 1, "caseId": "a", "calls": [
             {"order": 1, "phase": "MAPPING", "kind": "SECTION_CLASSIFY", "endpoint": "/c", "requestDigest": "d1",
              "request": {"schemaVersion": 1}, "expected": {"gs1": "PERSONAL", "gs2": "PROJECT", "gs3": "NONE"},
              "estimatedModelCalls": 1},
             {"order": 2, "phase": "MAPPING", "kind": "GENERIC_FIELDS", "endpoint": "/f", "requestDigest": "d2",
              "request": {"schemaVersion": 2, "sections": [
                {"sectionId": "gs1", "category": "PERSONAL", "fields": [{"candidateId": "field-1"}]},
                {"sectionId": "gs2", "category": "PROJECT", "fields": [], "items": [{"fields": [{"candidateId": "field-2"}]}]},
                {"sectionId": "gs3", "category": "NONE", "fields": [{"candidateId": "field-3"}]}]},
              "expected": {"field-1": "k1", "field-2": "k2", "field-3": null}, "estimatedModelCalls": 1}]}""");
        EvaluationRun run = register(loader, 1);
        List<JsonNode> fieldRequests = new ArrayList<>();
        CallExecutor executor = new CallExecutor((kind, request, target) -> {
            if (kind == CallKind.SECTION_CLASSIFY) {
                return JSON.readTree("{\"status\": \"COMPLETE\", \"sections\": ["
                    + "{\"sectionId\": \"gs1\", \"category\": \"PERSONAL\"},"
                    + "{\"sectionId\": \"gs2\", \"category\": \"LANGUAGE\"},"
                    + "{\"sectionId\": \"gs3\", \"category\": \"ABSTAIN\"}]}");
            }
            fieldRequests.add(request);
            String second = fieldRequests.size() == 1 ? "k2" : "k9";
            return JSON.readTree("{\"status\": \"COMPLETE\", \"fields\": ["
                + "{\"candidateId\": \"field-1\", \"profileFieldKey\": \"k1\", \"confidence\": 0.9},"
                + "{\"candidateId\": \"field-2\", \"profileFieldKey\": \"" + second + "\", \"confidence\": 0.9},"
                + "{\"candidateId\": \"field-3\", \"profileFieldKey\": null, \"confidence\": 0.9}]}");
        });

        new EvaluationWorker(runs, results, loader, executor, new PromptCatalog(), List.of(PROMPT),
            EvaluationTestData.PROVIDERS, 100, Clock.fixed(NOW, ZoneOffset.UTC), "worker", Duration.ofMinutes(5)).runOnce();

        assertThat(fieldRequests).hasSize(2);
        JsonNode again = fieldRequests.get(1).path("sections");
        assertThat(again).hasSize(2);
        assertThat(again.path(0).path("sectionId").asString()).isEqualTo("gs2");
        assertThat(again.path(0).path("category").asString()).isEqualTo("LANGUAGE");
        assertThat(again.path(1).path("category").asString()).isEqualTo("ABSTAIN");
        assertThat(fieldRequests.get(0).path("sections").path(1).path("category").asString()).isEqualTo("PROJECT");
        CallResultRecord fields = results.list(run.id()).get(1);
        assertThat(fields.observed().get("field-2").value()).isEqualTo("k2");
        assertThat(fields.chained().get("field-1").value()).isEqualTo("k1");
        assertThat(fields.chained().get("field-2").value()).isEqualTo("k9");
    }

    @Test
    @DisplayName("섹션을 모두 맞게 분류하면 다시 묻지 않고 칸 매핑 답을 실제 흐름의 답으로 쓴다")
    void doesNotAskAgainWhenEverySectionIsCorrect() {
        EvaluationRun run = register(1);

        worker(answerAll(), 100).runOnce();

        assertThat(executed).containsExactly("SECTION_CLASSIFY", "GENERIC_FIELDS");
        CallResultRecord fields = results.list(run.id()).get(1);
        assertThat(fields.chained()).isEqualTo(fields.observed());
    }

    private EvaluationWorker worker(Function<CallKind, JsonNode> responses, int maxModelCalls) {
        return new EvaluationWorker(runs, results, loader(), executor(responses), new PromptCatalog(), List.of(PROMPT), EvaluationTestData.PROVIDERS,
            maxModelCalls, Clock.fixed(NOW, ZoneOffset.UTC), "worker", Duration.ofMinutes(5));
    }

    private CallExecutor executor(Function<CallKind, JsonNode> responses) {
        return new CallExecutor((kind, request, settings) -> {
            executed.add(kind.name());
            ModelCallRecording.record(new Attempt("jev", "answer", 1_000L, 200, Outcome.SUCCESS, 10L, 2L, "jev-x"));
            return responses.apply(kind);
        });
    }

    private EvaluationRun register(int repetitions) {
        return register(loader(), repetitions);
    }

    private EvaluationRun register(DatasetLoader loader, int repetitions) {
        RunService service = new RunService(runs, loader, new PromptCatalog(), List.of(PROMPT),
            EvaluationTestData.PROVIDERS, new EvaluationSettings(1000, 20, "test", Map.of("field-batch-size", 5)),
            Clock.fixed(NOW.minusSeconds(60), ZoneOffset.UTC));
        return service.register(new RunRequest("synthetic", 1, "tuning", repetitions, "v1", Map.of()), "tester");
    }

    private static Function<CallKind, JsonNode> answerAll() {
        return kind -> JSON.readTree(kind == CallKind.SECTION_CLASSIFY
            ? "{\"status\": \"COMPLETE\", \"sections\": [{\"sectionId\": \"gs1\", \"category\": \"PERSONAL\"}]}"
            : "{\"status\": \"COMPLETE\", \"fields\": [{\"candidateId\": \"field-1\", \"profileFieldKey\": \"contact.contact.email\"}]}");
    }

    private static DatasetLoader loader() {
        return loader("""
            {"schemaVersion": 1, "caseId": "a", "calls": [
             {"order": 1, "phase": "MAPPING", "kind": "SECTION_CLASSIFY", "endpoint": "/c", "requestDigest": "d1",
              "request": {"schemaVersion": 1}, "expected": {"gs1": "PERSONAL"}, "estimatedModelCalls": 1},
             {"order": 2, "phase": "MAPPING", "kind": "GENERIC_FIELDS", "endpoint": "/f", "requestDigest": "d2",
              "request": {"schemaVersion": 2}, "expected": {"field-1": "contact.contact.email"}, "estimatedModelCalls": 1}]}""");
    }

    private static DatasetLoader loader(String caseJson) {
        Map<String, String> files = new HashMap<>();
        String ds = "evaluation/datasets/synthetic/v1/";
        files.put("evaluation/profiles/v1/p.json", "{}");
        files.put(ds + "cases/a.json", caseJson);
        files.put(ds + "gt/a.json", "{}");
        Map<String, String> digests = new TreeMap<>();
        files.forEach((path, text) -> digests.put(path, sha(text)));
        files.put(ds + "manifest.json", """
            {"schemaVersion": 1, "datasetId": "synthetic", "version": 1,
             "profiles": [{"profileId": "p", "file": "evaluation/profiles/v1/p.json", "sha256": "%s"}],
             "cases": [{"caseId": "a", "split": "tuning", "siteId": "s", "state": "a", "profileId": "p",
               "file": "%scases/a.json", "sha256": "%s", "groundTruth": {"file": "%sgt/a.json", "sha256": "%s"},
               "fixture": {"id": "fx", "sha256": "f"},
               "review": {"privacy": "PASSED", "structure": "PASSED", "mappingTruth": "HUMAN_REVIEWED",
                 "preparationTruth": "HUMAN_REVIEWED", "inputIdentity": "SOURCE_PIPELINE_VERIFIED"}}]}"""
            .formatted(digests.get("evaluation/profiles/v1/p.json"), ds, digests.get(ds + "cases/a.json"), ds,
                digests.get(ds + "gt/a.json")));
        return new DatasetLoader(path -> Optional.ofNullable(files.get(path))
            .map(text -> text.getBytes(StandardCharsets.UTF_8)));
    }

    private static String sha(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(text.getBytes(StandardCharsets.UTF_8)));
        }
        catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }
}
