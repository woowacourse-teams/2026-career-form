package com.careerform.evaluation.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import com.careerform.evaluation.domain.EvaluationSettings;
import com.careerform.evaluation.domain.EvaluationRun;
import com.careerform.evaluation.domain.RunStatus;
import com.careerform.evaluation.domain.RunVersions;
import com.careerform.evaluation.dto.request.RunRequest;
import com.careerform.evaluation.exception.RunRejected;
import com.careerform.evaluation.repository.InMemoryRunStore;
import com.careerform.ai.model.PromptSource;

@DisplayName("평가 실행 등록과 상태 관리")
class RunServiceTest {

    private static final Instant NOW = Instant.parse("2026-10-30T03:00:00Z");
    private final InMemoryRunStore store = new InMemoryRunStore();
    private final MutablePrompt prompt = new MutablePrompt("Map fields.{questionId} safely.");
    private final MutablePrompt openAiPrompt = new MutablePrompt("openai-system", "Answer the questions.");
    private final EvaluationProviders providers = new EvaluationProviders(List.of(
        new EvaluationProviders.Provider("jev", List.of("jev-latest"), Map.of("timeout-ms", "8000"), List.of(),
            model -> null),
        new EvaluationProviders.Provider("openai", List.of("gpt-6-luna", "gpt-5.6-luna"),
            Map.of("reasoning-effort", "none", "timeout-ms", "30000"), List.of(openAiPrompt), model -> null)));
    private final RunService service = new RunService(store, catalog(), new PromptCatalog(), List.of(prompt),
        providers, settings(200), Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    @DisplayName("등록하면 QUEUED 상태와 데이터셋·프롬프트·코드·설정·채점 기준 버전을 저장한다")
    void registersQueuedRunWithVersions() {
        EvaluationRun run = service.register(request(2, Map.of(), "v1"), "tester");

        assertThat(run.status()).isEqualTo(RunStatus.QUEUED);
        assertThat(run.requestedBy()).isEqualTo("tester");
        assertThat(run.requestedAt()).isEqualTo(NOW);
        assertThat(run.repetitions()).isEqualTo(2);
        assertThat(run.plannedCalls()).isEqualTo(6);
        assertThat(run.estimatedModelCalls()).isEqualTo(20);
        RunVersions versions = run.versions();
        assertThat(versions.datasetDigest()).isEqualTo("dataset-digest");
        assertThat(versions.split()).isEqualTo("tuning");
        assertThat(versions.promptDigest()).matches("[0-9a-f]{64}");
        assertThat(versions.promptVersion()).isEqualTo("v1");
        assertThat(versions.codeVersion()).isEqualTo("image@sha256:abc");
        assertThat(versions.provider()).isEqualTo("jev");
        assertThat(versions.model()).isEqualTo("jev-latest");
        assertThat(versions.scoringVersion()).isEqualTo(RunService.SCORING_VERSION);
        assertThat(versions.settings()).containsEntry("field-batch-size", "5").containsEntry("section-concurrency", "3")
            .containsEntry("timeout-ms", "8000");
        assertThat(store.find(run.id())).contains(run);
        assertThat(store.findPromptSnapshot(versions.promptDigest())).isPresent();
    }

    @Test
    @DisplayName("진행 중인 실행이 있으면 새 등록을 거부하고 기존 실행 ID와 같은 지문 여부를 알려 준다")
    void rejectsWhileAnotherRunIsActive() {
        EvaluationRun first = service.register(request(1, Map.of(), null), "tester");

        assertThatThrownBy(() -> service.register(request(1, Map.of(), null), "other"))
            .isInstanceOfSatisfying(RunRejected.class, rejected -> {
                assertThat(rejected.code()).isEqualTo(RunRejected.Code.RUN_ACTIVE);
                assertThat(rejected.activeRunId()).isEqualTo(first.id());
                assertThat(rejected.sameFingerprint()).isTrue();
            });
        assertThatThrownBy(() -> service.register(request(3, Map.of(), null), "other"))
            .isInstanceOfSatisfying(RunRejected.class, rejected -> assertThat(rejected.sameFingerprint()).isFalse());
    }

    @Test
    @DisplayName("끝난 실행 뒤에는 같은 조건으로 다시 등록할 수 있다")
    void allowsRerunAfterTerminalState() {
        EvaluationRun first = service.register(request(1, Map.of(), null), "tester");
        service.cancel(first.id());

        EvaluationRun second = service.register(request(1, Map.of(), null), "tester");

        assertThat(second.id()).isNotEqualTo(first.id());
        assertThat(second.fingerprint()).isEqualTo(first.fingerprint());
    }

    @Test
    @DisplayName("예상 모델 호출 수가 실행당 한도를 넘으면 거부한다")
    void rejectsOverBudget() {
        RunService tight = new RunService(store, catalog(), new PromptCatalog(), List.of(prompt), providers, settings(39),
            Clock.fixed(NOW, ZoneOffset.UTC));

        assertThatThrownBy(() -> tight.register(request(4, Map.of(), null), "tester"))
            .isInstanceOfSatisfying(RunRejected.class,
                rejected -> assertThat(rejected.code()).isEqualTo(RunRejected.Code.BUDGET_EXCEEDED));
        assertThat(store.all()).isEmpty();
    }

    @Test
    @DisplayName("데이터셋, 분할, 반복 수, 설정 덮어쓰기를 검증한다")
    void validatesRequest() {
        assertCode(new RunRequest("missing", 1, "tuning", 1, null, Map.of()), RunRejected.Code.UNKNOWN_DATASET);
        assertCode(new RunRequest("generic-matching", 1, "holdout", 1, null, Map.of()), RunRejected.Code.UNKNOWN_SPLIT);
        assertCode(request(0, Map.of(), null), RunRejected.Code.INVALID_REPETITIONS);
        assertCode(request(21, Map.of(), null), RunRejected.Code.INVALID_REPETITIONS);
        assertCode(request(1, Map.of("timeout-ms", 1), null), RunRejected.Code.INVALID_OVERRIDE);
        assertCode(request(1, Map.of("field-batch-size", 129), null), RunRejected.Code.INVALID_OVERRIDE);
        assertCode(request(1, Map.of("section-concurrency", 0), null), RunRejected.Code.INVALID_OVERRIDE);
        assertCode(request(1, Map.of("whole-form", 2), null), RunRejected.Code.INVALID_OVERRIDE);
        assertCode(request(1, Map.of(), "v 1!"), RunRejected.Code.INVALID_PROMPT_VERSION);
    }

    @Test
    @DisplayName("설정 덮어쓰기는 지문과 버전 설정에 반영된다")
    void overridesChangeFingerprint() {
        EvaluationRun base = service.register(request(1, Map.of(), null), "tester");
        service.cancel(base.id());

        EvaluationRun batched = service.register(request(1, Map.of("field-batch-size", 10), null), "tester");

        assertThat(batched.versions().settings()).containsEntry("field-batch-size", "10");
        assertThat(batched.fingerprint()).isNotEqualTo(base.fingerprint());
    }

    @Test
    @DisplayName("프롬프트 문구가 바뀌면 다른 프롬프트 해시로 등록되고 두 버전의 전문이 모두 남는다")
    void promptChangeCreatesNewDigest() {
        EvaluationRun before = service.register(request(1, Map.of(), "v1"), "tester");
        service.cancel(before.id());
        prompt.text = "Map fields.{questionId} carefully.";

        EvaluationRun after = service.register(request(1, Map.of(), "v2"), "tester");

        assertThat(after.versions().promptDigest()).isNotEqualTo(before.versions().promptDigest());
        assertThat(store.findPromptSnapshot(before.versions().promptDigest()).orElseThrow().parts())
            .containsValue("Map fields.{questionId} safely.");
        assertThat(store.findPromptSnapshot(after.versions().promptDigest()).orElseThrow().parts())
            .containsValue("Map fields.{questionId} carefully.");
    }

    @Test
    @DisplayName("고른 공급자와 모델을 버전·지문에 남기고, 그 공급자의 설정과 프롬프트 조각을 함께 기록한다")
    void registersChosenProviderAndModel() {
        EvaluationRun jev = service.register(request(1, Map.of(), null), "tester");
        service.cancel(jev.id());

        EvaluationRun gpt = service.register(new RunRequest("generic-matching", 1, "tuning", 1, null, Map.of(),
            "openai", "gpt-6-luna"), "tester");

        assertThat(gpt.versions().provider()).isEqualTo("openai");
        assertThat(gpt.versions().model()).isEqualTo("gpt-6-luna");
        assertThat(gpt.versions().settings()).containsEntry("reasoning-effort", "none")
            .containsEntry("timeout-ms", "30000").containsEntry("field-batch-size", "5");
        assertThat(gpt.fingerprint()).isNotEqualTo(jev.fingerprint());
        assertThat(gpt.versions().promptDigest()).isNotEqualTo(jev.versions().promptDigest());
        assertThat(store.findPromptSnapshot(gpt.versions().promptDigest()).orElseThrow().parts())
            .containsValues("Map fields.{questionId} safely.", "Answer the questions.");
        service.cancel(gpt.id());

        EvaluationRun defaultModel = service.register(new RunRequest("generic-matching", 1, "tuning", 1, null,
            Map.of(), "openai", null), "tester");
        assertThat(defaultModel.versions().model()).isEqualTo("gpt-6-luna");
    }

    @Test
    @DisplayName("여러 모델을 고르면 같은 조건의 실행을 모델마다 하나씩 한 비교로 등록하고 첫 실행만 바로 대기열에 넣는다")
    void registersComparisonAcrossModels() {
        RunService.Registered registered = service.registerAll(comparison(List.of(
            new RunRequest.Target("jev", "jev-latest"), new RunRequest.Target("openai", "gpt-6-luna"),
            new RunRequest.Target("openai", "gpt-5.6-luna"))), "tester");

        assertThat(registered.comparisonId()).isNotBlank();
        assertThat(registered.runs()).extracting(run -> run.versions().provider() + "/" + run.versions().model())
            .containsExactly("jev/jev-latest", "openai/gpt-6-luna", "openai/gpt-5.6-luna");
        assertThat(registered.runs()).allSatisfy(run -> {
            assertThat(run.comparisonId()).isEqualTo(registered.comparisonId());
            assertThat(run.versions().split()).isEqualTo("tuning");
            assertThat(run.versions().promptVersion()).isEqualTo("baseline");
            assertThat(run.repetitions()).isEqualTo(2);
        });
        assertThat(store.comparison(registered.comparisonId())).extracting(EvaluationRun::status)
            .containsExactly(RunStatus.QUEUED, RunStatus.WAITING, RunStatus.WAITING);
    }

    @Test
    @DisplayName("기존 비교에 없는 모델과 조합은 같은 비교에 이어 붙이고, 이미 있는 모델이나 조건이 다른 실행은 거절한다")
    void appendsToExistingComparison() {
        RunService.Registered first = service.registerAll(
            comparison(List.of(new RunRequest.Target("jev", "jev-latest"))), "tester");
        service.cancel(first.runs().getFirst().id());
        RunService.Registered again = service.registerAll(append(first.comparisonId(), 2, "jev", "jev-latest"), "tester");
        store.claim("worker", java.time.Instant.parse("2026-12-10T00:00:00Z"), java.time.Duration.ofMinutes(1));
        store.finish(again.runs().getFirst().id(), "worker", RunStatus.COMPLETED,
            java.time.Instant.parse("2026-12-10T00:01:00Z"));

        assertCode(append(first.comparisonId(), 2, "jev", "jev-latest"), RunRejected.Code.INVALID_TARGETS);
        assertCode(append(first.comparisonId(), 3, "openai", "gpt-6-luna"), RunRejected.Code.COMPARISON_MISMATCH);
        // 코드가 바뀐 뒤에는 같은 비교에 넣지 않는다. 모델 차이와 코드 차이를 구분할 수 없게 된다.
        RunService changed = new RunService(store, catalog(), new PromptCatalog(), List.of(prompt), providers,
            new EvaluationSettings(1000, 20, "other-code", Map.of("field-batch-size", 5)), Clock.fixed(NOW, ZoneOffset.UTC));
        assertThatThrownBy(() -> changed.registerAll(append(first.comparisonId(), 2, "openai", "gpt-6-luna"), "tester"))
            .isInstanceOfSatisfying(RunRejected.class,
                rejected -> assertThat(rejected.code()).isEqualTo(RunRejected.Code.COMPARISON_MISMATCH));
        assertCode(append("unknown", 2, "openai", "gpt-6-luna"), RunRejected.Code.UNKNOWN_RUN);

        String combination = "jev/jev-latest+jev/jev-latest+openai/gpt-6-luna";
        RunService.Registered appended =
            service.registerAll(append(first.comparisonId(), 2, "combo", combination), "tester");

        assertThat(appended.comparisonId()).isEqualTo(first.comparisonId());
        assertThat(appended.runs()).singleElement()
            .satisfies(run -> assertThat(run.versions().model()).isEqualTo(combination));
        assertThat(store.comparison(first.comparisonId())).hasSize(3);
    }

    private static RunRequest append(String comparisonId, int repetitions, String provider, String model) {
        return new RunRequest("generic-matching", 1, "tuning", repetitions, "baseline", Map.of(), null, null,
            List.of(RunRequest.Target.of(provider, model)), comparisonId);
    }

    @Test
    @DisplayName("비교 대상은 1~5개, 중복 없이, 모두 유효해야 하고 하나라도 틀리면 아무것도 등록하지 않는다")
    void validatesComparisonTargets() {
        assertCode(comparison(List.of()), RunRejected.Code.INVALID_TARGETS);
        assertCode(comparison(List.of(new RunRequest.Target("jev", "jev-latest"),
            new RunRequest.Target("jev", "jev-latest"))), RunRejected.Code.INVALID_TARGETS);
        assertCode(comparison(java.util.Collections.nCopies(6, new RunRequest.Target("jev", "jev-latest"))),
            RunRejected.Code.INVALID_TARGETS);
        assertCode(comparison(List.of(new RunRequest.Target("jev", "jev-latest"),
            new RunRequest.Target("openai", "gpt-4o"))), RunRejected.Code.UNKNOWN_MODEL);
        assertThat(store.all()).isEmpty();
    }

    @Test
    @DisplayName("비교 실행 하나를 취소하면 같은 비교의 끝나지 않은 실행이 모두 취소된다")
    void cancellingComparisonCancelsPendingRuns() {
        RunService.Registered registered = service.registerAll(comparison(List.of(
            new RunRequest.Target("jev", "jev-latest"), new RunRequest.Target("openai", "gpt-6-luna"))), "tester");

        service.cancel(registered.runs().get(1).id());

        assertThat(store.comparison(registered.comparisonId())).extracting(EvaluationRun::status)
            .containsOnly(RunStatus.CANCELLED);
    }

    private static RunRequest comparison(List<RunRequest.Target> targets) {
        return new RunRequest("generic-matching", 1, "tuning", 2, "baseline", Map.of(), null, null, targets);
    }

    @Test
    @DisplayName("등록되지 않은 공급자나 그 공급자가 허용하지 않은 모델은 거부한다")
    void rejectsUnknownProviderOrModel() {
        assertCode(new RunRequest("generic-matching", 1, "tuning", 1, null, Map.of(), "gemma", null),
            RunRejected.Code.UNKNOWN_PROVIDER);
        assertCode(new RunRequest("generic-matching", 1, "tuning", 1, null, Map.of(), "openai", "gpt-4o"),
            RunRejected.Code.UNKNOWN_MODEL);
        assertCode(new RunRequest("generic-matching", 1, "tuning", 1, null, Map.of(), "jev", "gpt-6-luna"),
            RunRejected.Code.UNKNOWN_MODEL);
    }

    @Test
    @DisplayName("대기 중 취소는 바로 CANCELLED, 실행 중 취소는 요청 표시만 남기고, 끝난 실행은 그대로 둔다")
    void cancelDependsOnState() {
        EvaluationRun queued = service.register(request(1, Map.of(), null), "tester");
        assertThat(service.cancel(queued.id()).status()).isEqualTo(RunStatus.CANCELLED);
        assertThat(service.cancel(queued.id()).status()).isEqualTo(RunStatus.CANCELLED);

        EvaluationRun running = service.register(request(1, Map.of(), null), "tester");
        assertThat(store.transition(running.id(), RunStatus.QUEUED, RunStatus.RUNNING, NOW)).isTrue();
        EvaluationRun requested = service.cancel(running.id());
        assertThat(requested.status()).isEqualTo(RunStatus.RUNNING);
        assertThat(requested.cancelRequested()).isTrue();

        assertThatThrownBy(() -> service.cancel("missing"))
            .isInstanceOfSatisfying(RunRejected.class,
                rejected -> assertThat(rejected.code()).isEqualTo(RunRejected.Code.UNKNOWN_RUN));
    }

    private void assertCode(RunRequest request, RunRejected.Code code) {
        assertThatThrownBy(() -> service.registerAll(request, "tester"))
            .isInstanceOfSatisfying(RunRejected.class, rejected -> assertThat(rejected.code()).isEqualTo(code));
    }

    private static RunRequest request(int repetitions, Map<String, Integer> overrides, String promptVersion) {
        return new RunRequest("generic-matching", 1, "tuning", repetitions, promptVersion, overrides);
    }

    private static DatasetCatalog catalog() {
        return (id, version) -> "generic-matching".equals(id) && version == 1
            ? Optional.of(new DatasetCatalog.DatasetSummary(id, version, "dataset-digest",
                Map.of("tuning", new DatasetCatalog.SplitSummary(1, 3, 10),
                    "final", new DatasetCatalog.SplitSummary(1, 4, 12))))
            : Optional.empty();
    }

    private static EvaluationSettings settings(int maxModelCalls) {
        return new EvaluationSettings(maxModelCalls, 20, "image@sha256:abc",
            Map.of("field-batch-size", 5, "section-concurrency", 3, "max-concurrent", 10));
    }

    private static final class MutablePrompt implements PromptSource {
        private final String id;
        private String text;

        private MutablePrompt(String text) {
            this("test", text);
        }

        private MutablePrompt(String id, String text) {
            this.id = id;
            this.text = text;
        }

        @Override public String promptSourceId() { return id; }
        @Override public Map<String, String> promptParts() { return Map.of("instructions", text); }
    }
}
