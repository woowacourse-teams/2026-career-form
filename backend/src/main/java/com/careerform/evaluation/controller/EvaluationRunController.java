package com.careerform.evaluation.controller;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import com.careerform.evaluation.config.ConditionalOnProtectedEvaluation;
import com.careerform.evaluation.domain.DatasetInspection;
import com.careerform.evaluation.dto.response.DatasetView;
import com.careerform.evaluation.service.DatasetLoader;
import com.careerform.evaluation.service.DatasetLoader.ResourceSource;
import com.careerform.evaluation.domain.DatasetNames;
import com.careerform.evaluation.exception.DatasetRejected;
import com.careerform.evaluation.domain.EvaluationCase;
import com.careerform.evaluation.domain.LoadedDataset;
import com.careerform.evaluation.dto.response.PromptHistoryEntry;
import com.careerform.evaluation.dto.response.ProviderView;
import com.careerform.evaluation.dto.request.RunRequest;
import com.careerform.evaluation.dto.response.RunView;
import com.careerform.evaluation.domain.PromptSnapshot;
import com.careerform.evaluation.domain.CallResultRecord;
import com.careerform.evaluation.service.EvaluationProviders;
import com.careerform.evaluation.domain.EvaluationRun;
import com.careerform.evaluation.domain.EvaluationSettings;
import com.careerform.evaluation.service.EvaluationSeedRecords;
import com.careerform.evaluation.service.ItemReport;
import com.careerform.evaluation.service.ItemReport.Item;
import com.careerform.evaluation.service.RescoringService;
import com.careerform.evaluation.repository.ResultStore;
import com.careerform.evaluation.service.RunDeletionService;
import com.careerform.evaluation.exception.RunRejected;
import com.careerform.evaluation.service.RunReporter;
import com.careerform.evaluation.service.RunService;
import com.careerform.evaluation.service.RunService.Registered;
import com.careerform.evaluation.repository.RunStore;
import com.careerform.evaluation.domain.Scoring;

/**
 * 평가 실행 API. 품질 확인 비밀번호로 보호한다(QualityApiFilter). 등록은 실행 ID만 돌려주고 별도 작업자가 실행한다.
 * 조회는 저장한 원자료에서 보고를 다시 계산하므로 진행 중이면 부분 결과가 나온다.
 */
@RestController
@ConditionalOnProtectedEvaluation
@RequestMapping("/api/v1/evaluations")
public final class EvaluationRunController {

    private static final Pattern REQUESTER = Pattern.compile("[0-9A-Za-z가-힣._-]{1,32}");
    private static final String DEFAULT_REQUESTER = "quality-admin";

    private final RunService runs;
    private final RunStore store;
    private final ResultStore results;
    private final RescoringService scorings;
    private final DatasetLoader datasets;
    private final ResourceSource resources;
    private final EvaluationProviders providers;
    private final RunDeletionService deletions;
    private final boolean recordDeleteEnabled;
    private final String codeVersion;
    private final RunReporter reporter = new RunReporter();
    private final Map<String, Optional<LoadedDataset>> loaded = new ConcurrentHashMap<>();
    private final JsonMapper json = JsonMapper.builder().build();

    public EvaluationRunController(
        RunService runs,
        RunStore store,
        ResultStore results,
        RescoringService scorings,
        DatasetLoader datasets,
        ResourceSource resources,
        EvaluationProviders providers,
        RunDeletionService deletions,
        EvaluationSettings settings,
        @Value("${career-form.evaluation.record-delete-enabled:false}") boolean recordDeleteEnabled
    ) {
        this.deletions = deletions;
        this.codeVersion = settings.codeVersion();
        this.recordDeleteEnabled = recordDeleteEnabled;
        this.runs = runs;
        this.store = store;
        this.results = results;
        this.scorings = scorings;
        this.datasets = datasets;
        this.resources = resources;
        this.providers = providers;
    }

    @GetMapping("/providers")
    public List<ProviderView> providers() {
        return providers.all().stream()
            .map(provider -> new ProviderView(provider.name(), provider.defaultModel(), provider.models())).toList();
    }

    @PostMapping("/runs")
    public ResponseEntity<Map<String, Object>> register(
        @RequestBody RunRequest request,
        @RequestHeader(value = "X-Evaluation-Requester", required = false) String requester
    ) {
        Registered registered = runs.registerAll(request, requester(requester));
        EvaluationRun first = registered.runs().getFirst();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("runId", first.id());
        body.put("status", first.status());
        if (registered.comparisonId() != null) {
            body.put("comparisonId", registered.comparisonId());
            body.put("runIds", registered.runs().stream().map(EvaluationRun::id).toList());
        }
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(body);
    }

    /** 비교에 속한 모델별 실행과 원자료에서 다시 계산한 보고. 등록 순서다. */
    @GetMapping("/comparisons/{comparisonId}")
    public ResponseEntity<List<RunView>> comparison(@PathVariable String comparisonId) {
        List<RunView> views = store.comparison(comparisonId).stream().map(this::view).toList();
        return views.isEmpty() ? ResponseEntity.notFound().build() : ResponseEntity.ok(views);
    }

    @GetMapping("/runs")
    public List<RunView> recent(@RequestParam(defaultValue = "20") int limit) {
        return store.recent(Math.min(Math.max(limit, 1), 100)).stream().map(this::view).toList();
    }

    @GetMapping("/runs/{runId}")
    public RunView find(@PathVariable String runId) {
        return view(runs.find(runId));
    }

    @GetMapping("/runs/{runId}/results")
    public List<CallResultRecord> results(@PathVariable String runId) {
        runs.find(runId);
        return results.list(runId);
    }

    /** 답을 채점 항목마다 모은 목록(칸 매핑, 섹션 분류, 선택 결정). 실행 때의 데이터셋을 찾을 수 없으면 빈 목록이다. */
    @GetMapping("/runs/{runId}/items")
    public List<Item> items(@PathVariable String runId) {
        EvaluationRun run = runs.find(runId);
        return dataset(run).map(dataset -> ItemReport.of(dataset, results.list(runId))).orElse(List.of());
    }

    /** 화면이 켜고 끌 기능. 기록 삭제는 로컬에서만 켠다. */
    @GetMapping("/capabilities")
    public Map<String, Object> capabilities() {
        return Map.of("recordDelete", true, "recordDeletePassword", !recordDeleteEnabled,
            "baselineOrder", EvaluationSeedRecords.names(), "codeVersion", codeVersion);
    }

    /**
     * 평가 기록 하나(비교 ID 또는 단독 실행 ID)를 지운다. 끝나지 않은 실행이 있으면 409다. 함께 쓰는 서버의 기록은 팀의 변경 이력이라,
     * 비밀번호 없이 지우기를 켠 서버(로컬)가 아니면 로그인 비밀번호를 다시 받아(Base64) 로그인에 쓴 것과 같을 때만 지운다.
     * 로그인 비밀번호는 필터가 이미 확인했으므로 같은지만 본다.
     */
    @DeleteMapping("/records/{recordKey}")
    public ResponseEntity<?> deleteRecord(
        @PathVariable String recordKey,
        @RequestHeader(value = "X-Evaluation-Requester", required = false) String requester,
        @RequestHeader(value = "Authorization", required = false) String authorization,
        @RequestHeader(value = "X-Evaluation-Delete-Password", required = false) String confirmation
    ) {
        if (!recordDeleteEnabled) {
            if (confirmation == null || confirmation.isBlank()) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("code", "PASSWORD_REQUIRED"));
            }
            if (!sameAsLogin(authorization, confirmation)) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("code", "PASSWORD_MISMATCH"));
            }
        }
        return ResponseEntity.ok(deletions.delete(recordKey, requester(requester)));
    }

    private static boolean sameAsLogin(String authorization, String confirmation) {
        if (authorization == null || !authorization.startsWith("Basic ")) {
            return false;
        }
        try {
            Base64.Decoder decoder = Base64.getDecoder();
            String login = new String(decoder.decode(authorization.substring(6)), StandardCharsets.UTF_8);
            byte[] entered = decoder.decode(confirmation);
            return login.startsWith("quality:") && MessageDigest.isEqual(
                login.substring(8).getBytes(StandardCharsets.UTF_8), entered);
        }
        catch (IllegalArgumentException exception) {
            return false;
        }
    }

    @PostMapping("/runs/{runId}/cancel")
    public RunView cancel(@PathVariable String runId) {
        return view(runs.cancel(runId));
    }

    @PostMapping("/runs/{runId}/scorings")
    public ResponseEntity<Scoring> rescore(
        @PathVariable String runId,
        @RequestHeader(value = "X-Evaluation-Requester", required = false) String requester
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(scorings.rescore(runId, requester(requester)));
    }

    @GetMapping("/runs/{runId}/scorings")
    public List<Scoring> scorings(@PathVariable String runId) {
        runs.find(runId);
        return scorings.history(runId);
    }

    /** 현재 버전과 공고·화면 이름. 평가 화면은 이 값으로 그리므로 공고를 더할 때 화면 코드를 고치지 않는다. */
    @GetMapping("/datasets/{datasetId}/catalog")
    public ResponseEntity<DatasetNames> datasetCatalog(@PathVariable String datasetId) {
        return datasets.names(datasetId).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/datasets/{datasetId}/v{version}")
    public ResponseEntity<DatasetView> dataset(@PathVariable String datasetId, @PathVariable int version) {
        DatasetInspection inspection;
        try {
            inspection = datasets.inspect(datasetId, version);
        }
        catch (DatasetRejected rejected) {
            return rejected.code() == DatasetRejected.Code.NOT_FOUND ? ResponseEntity.notFound().build()
                : ResponseEntity.unprocessableContent().build();
        }
        Map<String, JsonNode> profiles = new LinkedHashMap<>();
        inspection.dataset().cases().stream().map(EvaluationCase::profileId).distinct().forEach(profileId ->
            resources.read("evaluation/profiles/v1/" + profileId + ".json")
                .ifPresent(bytes -> profiles.put(profileId, json.readTree(bytes).path("profile"))));
        return ResponseEntity.ok(DatasetView.of(inspection, profiles));
    }

    /** 프롬프트 버전 이력. 최근 실행 500건에서 지문마다 처음 쓴 순서로 모은다. 같은 지문이면 같은 프롬프트다. */
    @GetMapping("/prompts")
    public List<PromptHistoryEntry> promptHistory() {
        Map<String, List<EvaluationRun>> byDigest = new LinkedHashMap<>();
        store.recent(500).stream()
            .sorted(Comparator.comparing(EvaluationRun::requestedAt))
            .forEach(run -> byDigest.computeIfAbsent(run.versions().promptDigest(), key -> new ArrayList<>()).add(run));
        return byDigest.entrySet().stream().map(entry -> {
            List<EvaluationRun> runs = entry.getValue();
            EvaluationRun first = runs.getFirst();
            List<String> names = runs.stream().map(run -> run.versions().promptVersion())
                .filter(Objects::nonNull).distinct().toList();
            return new PromptHistoryEntry(entry.getKey(), first.versions().provider(), first.requestedAt(), names,
                runs.size());
        }).toList();
    }

    @GetMapping("/prompts/{digest}")
    public ResponseEntity<PromptSnapshot> prompt(@PathVariable String digest) {
        return store.findPromptSnapshot(digest).map(ResponseEntity::ok)
            .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @ExceptionHandler(RunRejected.class)
    public ResponseEntity<Map<String, Object>> rejected(RunRejected rejected) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", rejected.code());
        HttpStatus status = switch (rejected.code()) {
            case UNKNOWN_RUN -> HttpStatus.NOT_FOUND;
            case RUN_ACTIVE -> HttpStatus.CONFLICT;
            default -> HttpStatus.BAD_REQUEST;
        };
        if (rejected.code() == RunRejected.Code.RUN_ACTIVE) {
            body.put("activeRunId", rejected.activeRunId());
            body.put("sameFingerprint", rejected.sameFingerprint());
        }
        return ResponseEntity.status(status).body(body);
    }

    private RunView view(EvaluationRun run) {
        Map<String, Map<String, String>> truth = truth(run);
        Map<String, String> sites = new HashMap<>();
        dataset(run).ifPresent(dataset -> dataset.cases().forEach(c -> sites.put(c.caseId(), c.siteId())));
        return new RunView(run, reporter.report(run, results.list(run.id()),
            record -> truth.get(record.caseId() + "/" + record.order()), sites::get,
            dataset(run).map(LoadedDataset::gates).orElse(List.of())));
    }

    /** 실행 때의 데이터셋 정답표(사례/순서별). 데이터셋을 읽을 수 없거나 해시가 다르면 비어 있다. */
    private Map<String, Map<String, String>> truth(EvaluationRun run) {
        Map<String, Map<String, String>> calls = new HashMap<>();
        dataset(run).ifPresent(dataset -> dataset.cases().forEach(evaluationCase -> evaluationCase.calls()
            .forEach(call -> calls.put(evaluationCase.caseId() + "/" + call.order(), call.expected()))));
        return calls;
    }

    /** 실행 때의 데이터셋. 읽을 수 없거나 해시가 다르면 비어 있다. 같은 버전·해시는 한 번만 읽는다. */
    private Optional<LoadedDataset> dataset(EvaluationRun run) {
        String key = run.versions().datasetId() + "/v" + run.versions().datasetVersion() + "/"
            + run.versions().datasetDigest();
        return loaded.computeIfAbsent(key, ignored -> {
            try {
                LoadedDataset dataset = datasets.load(run.versions().datasetId(), run.versions().datasetVersion());
                return dataset.digest().equals(run.versions().datasetDigest()) ? Optional.of(dataset)
                    : Optional.empty();
            }
            catch (RuntimeException exception) {
                return Optional.empty();
            }
        });
    }

    private static String requester(String header) {
        return header != null && REQUESTER.matcher(header).matches() ? header : DEFAULT_REQUESTER;
    }
}
