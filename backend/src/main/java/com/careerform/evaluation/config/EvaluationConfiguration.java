package com.careerform.evaluation.config;

import jakarta.validation.Validator;
import java.io.IOException;
import java.net.InetAddress;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import tools.jackson.databind.json.JsonMapper;

import com.careerform.evaluation.config.OpenAiDecisionEvaluationConfiguration.OpenAiDecisionEvaluation;
import com.careerform.evaluation.config.PerplexityEvaluationConfiguration.PerplexityEvaluation;
import com.careerform.evaluation.domain.DatasetNames;
import com.careerform.evaluation.domain.EvaluationSettings;
import com.careerform.evaluation.domain.LoadedDataset;
import com.careerform.evaluation.domain.ProviderRegistration;
import com.careerform.evaluation.repository.MongoProviderRegistrationStore;
import com.careerform.evaluation.repository.MongoRecordNoteStore;
import com.careerform.evaluation.repository.MongoResultStore;
import com.careerform.evaluation.repository.MongoRunStore;
import com.careerform.evaluation.repository.MongoScoringStore;
import com.careerform.evaluation.repository.RecordNoteStore;
import com.careerform.evaluation.repository.ResultStore;
import com.careerform.evaluation.repository.RunStore;
import com.careerform.evaluation.repository.ScoringStore;
import com.careerform.evaluation.service.BehaviorFingerprint;
import com.careerform.evaluation.service.CallExecutor;
import com.careerform.evaluation.service.DatasetLoader.ResourceSource;
import com.careerform.evaluation.service.DatasetLoader;
import com.careerform.evaluation.service.EndpointPolicy;
import com.careerform.evaluation.service.EvaluationAutoRun.Settings;
import com.careerform.evaluation.service.EvaluationAutoRun;
import com.careerform.evaluation.service.EvaluationProviders.Provider;
import com.careerform.evaluation.service.EvaluationProviders;
import com.careerform.evaluation.service.EvaluationSeedRecords;
import com.careerform.evaluation.service.EvaluationWorker;
import com.careerform.evaluation.service.PromptCatalog;
import com.careerform.evaluation.service.ProviderKeys;
import com.careerform.evaluation.service.ProviderRegistry;
import com.careerform.evaluation.service.RescoringService;
import com.careerform.evaluation.service.RunDeletionService;
import com.careerform.evaluation.service.RunService;
import com.careerform.evaluation.service.ServiceProductCallGateway.ProductParts;
import com.careerform.evaluation.service.ServiceProductCallGateway;
import com.careerform.formanalysis.ai.analyzer.choice.ChoiceFieldAnalyzer;
import com.careerform.formanalysis.ai.analyzer.choice.ChoiceFieldSettings;
import com.careerform.formanalysis.ai.analyzer.choice.ChoiceInteractionAnalyzer;
import com.careerform.formanalysis.ai.analyzer.choice.ChoiceSectionAnalyzer;
import com.careerform.formanalysis.ai.analyzer.choice.ChoiceAnswerCache;
import com.careerform.ai.policy.ConcurrencyLimitedChoiceModel;
import com.careerform.ai.policy.RetryPolicy;
import com.careerform.ai.observation.ModelCallObserver;
import com.careerform.ai.model.ChoiceModel;
import com.careerform.ai.model.PromptSource;
import com.careerform.ai.jev.JevChoiceModel;
import com.careerform.ai.openai.OpenAiChoiceClient;
import com.careerform.ai.openai.OpenAiChoiceModel;
import com.careerform.ai.openai.OpenAiChoiceSettings;
import com.careerform.ai.openai.OpenAiTransport;
import com.careerform.formanalysis.ai.provider.openai.OpenAiChoicePrompt;
import com.careerform.formanalysis.common.domain.FieldInteractionPolicy;
import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.common.domain.SectionCategories;
import com.careerform.formanalysis.generic.interaction.application.mapper.InteractionAliasMapper;
import com.careerform.formanalysis.policy.application.routing.FormAnalysisRouter;

/**
 * 모델 평가 조립. career-form.evaluation.enabled=true일 때만 뜬다. 사용자 요청과 동시 호출 상한을 나눠 쓰므로
 * development 서버에서만 켠다. 실행 API는 품질 확인 비밀번호(career-form.quality)가 설정돼야 열린다.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProtectedEvaluation
public class EvaluationConfiguration {

    /** 공통 질문 문구(섹션 분류, 필드 매핑, 버튼·선택지 결정)만 내놓는 자리표시 모델. 호출하면 실패한다. */
    public static final ChoiceModel PROMPT_ONLY = new ChoiceModel() {
        @Override public String provider() { return "prompt-only"; }
        @Override public String model() { return "prompt-only"; }
        @Override public Map<String, Judgement> answer(Object state, Map<String, Question> questions) {
            throw new IllegalStateException("프롬프트 조각 전용 모델은 호출할 수 없습니다");
        }
        @Override public Map<String, String> choose(Object state, Map<String, Question> questions) {
            throw new IllegalStateException("프롬프트 조각 전용 모델은 호출할 수 없습니다");
        }
    };

    @Bean
    public EvaluationSettings evaluationSettings(
        @Value("${career-form.evaluation.max-model-calls-per-run:500}") int maxModelCalls,
        @Value("${career-form.evaluation.max-repetitions:20}") int maxRepetitions,
        @Value("${career-form.evaluation.commit:}") String commit,
        @Value("${career-form.evaluation.code-version:${career-form.quality.version:UNKNOWN}}") String codeVersion,
        @Value("${career-form.analysis.jev.field-batch-size:5}") int batch,
        @Value("${career-form.analysis.jev.section-concurrency:3}") int concurrency,
        @Value("${career-form.analysis.jev.max-concurrent:10}") int maxConcurrent
    ) {
        return new EvaluationSettings(maxModelCalls, maxRepetitions, EvaluationSettings.codeVersion(commit, codeVersion),
            Map.of("field-batch-size", batch, "section-concurrency", concurrency, "max-concurrent", maxConcurrent));
    }

    /**
     * 평가에서 고를 수 있는 공급자. JEV는 제품 JEV 연결이 있을 때, OpenAI와 Perplexity는 평가 전용 설정을 켜고 키가
     * 있을 때만 등록한다. 첫 항목이 기본 공급자다. 새 공급자는 선택 모델 구현과 여기 항목 하나로 추가하거나, OpenAI 호환이면
     * 평가 화면에서 등록한다(등록 공급자는 서버 설정 공급자 뒤에 붙는다).
     */
    @Bean
    public EvaluationProviders evaluationProviders(
        Optional<JevChoiceModel> jev,
        PerplexityEvaluation perplexity,
        OpenAiDecisionEvaluation openAiDecisions,
        ProviderRegistry registry,
        @Value("${career-form.analysis.jev.timeout-ms:8000}") int jevTimeoutMs,
        @Value("${career-form.analysis.jev.rate-limit-retries:2}") int jevRetries,
        @Value("${career-form.evaluation.openai.enabled:false}") boolean openAiEnabled,
        @Value("${career-form.evaluation.openai.api-key:}") String openAiKey,
        @Value("${career-form.evaluation.openai.models:gpt-6-luna}") List<String> openAiModels,
        @Value("${career-form.evaluation.openai.reasoning-effort:none}") String reasoningEffort,
        @Value("${career-form.evaluation.openai.timeout-ms:30000}") int openAiTimeoutMs,
        @Value("${career-form.evaluation.openai.min-confidence:${career-form.analysis.jev.min-confidence:0.8}}") double openAiMinConfidence,
        @Value("${career-form.evaluation.openai.rate-limit-retries:2}") int openAiRetries,
        ModelCallObserver observer
    ) {
        List<Provider> providers = new ArrayList<>();
        jev.ifPresent(model -> providers.add(Provider.of("jev", List.of(model.model()),
            Map.of("timeout-ms", String.valueOf(jevTimeoutMs), "rate-limit-retries", String.valueOf(jevRetries)),
            List.of(), ignored -> model)));
        if (openAiEnabled && !openAiKey.isBlank()) {
            OpenAiChoiceSettings settings = OpenAiChoiceSettings.openAi(OpenAiChoicePrompt.SYSTEM_PROMPT,
                openAiModels.getFirst(), reasoningEffort, openAiMinConfidence,
                RetryPolicy.exponential(openAiRetries, ProviderRegistration.RATE_LIMIT_BACKOFF));
            OpenAiChoiceModel base = new OpenAiChoiceModel(new OpenAiChoiceClient(
                OpenAiTransport.http(openAiKey, openAiTimeoutMs), settings, delay -> Thread.sleep(delay), observer));
            providers.add(Provider.of("openai", openAiModels,
                Map.of("reasoning-effort", reasoningEffort, "timeout-ms", String.valueOf(openAiTimeoutMs),
                    "min-confidence", String.valueOf(openAiMinConfidence),
                    "rate-limit-retries", String.valueOf(openAiRetries)),
                List.of(base), base::withModel));
        }
        providers.addAll(perplexity.providers());
        providers.addAll(openAiDecisions.providers());
        return new EvaluationProviders(providers, registry::providers);
    }

    /** 공급자와 무관한 공통 질문 문구. 제품 bean과 같은 클래스의 문구다. */
    @Bean
    public EvaluationPromptSources evaluationPromptSources(
        ProfileFields fields,
        SectionCategories categories
    ) {
        return new EvaluationPromptSources(List.of(new ChoiceSectionAnalyzer(PROMPT_ONLY, categories),
            new ChoiceFieldAnalyzer(PROMPT_ONLY, categories, fields, 1, 1, ChoiceAnswerCache.disabled()),
            new ChoiceInteractionAnalyzer(PROMPT_ONLY)));
    }

    public record EvaluationPromptSources(List<PromptSource> sources) {
    }

    @Bean
    public RunStore evaluationRunStore(MongoTemplate mongo) {
        return new MongoRunStore(mongo);
    }

    @Bean
    public ResultStore evaluationResultStore(MongoTemplate mongo) {
        return new MongoResultStore(mongo);
    }

    @Bean
    public ScoringStore evaluationScoringStore(MongoTemplate mongo) {
        return new MongoScoringStore(mongo);
    }

    /**
     * 화면에서 등록하는 OpenAI 호환 평가 공급자. 키는 서버 환경 변수 하나(CAREER_FORM_EVALUATION_PROVIDER_KEYS, 이름별 키와
     * 허용 호스트 JSON)로만 받고 DB에는 저장하지 않는다. 로컬 자체 서빙(http·내부 주소)은 allow-local을 켠 서버에서만,
     * 키 없는 공급자에만 허용한다.
     */
    @Bean
    public ProviderRegistry evaluationProviderRegistry(
        MongoTemplate mongo,
        @Value("${career-form.evaluation.provider-keys:}") String providerKeys,
        @Value("${career-form.evaluation.providers.allow-local:false}") boolean allowLocal,
        ModelCallObserver observer
    ) {
        ProviderKeys keys = ProviderKeys.parse(providerKeys);
        return new ProviderRegistry(new MongoProviderRegistrationStore(mongo),
            new EndpointPolicy(keys, allowLocal, EndpointPolicy.systemResolver()), keys, Clock.systemUTC(),
            OpenAiTransport::http, observer);
    }

    @Bean
    public ResourceSource evaluationResources() {
        return DatasetLoader.classpath(EvaluationConfiguration.class.getClassLoader());
    }

    @Bean
    public DatasetLoader evaluationDatasets(ResourceSource resources) {
        return new DatasetLoader(resources);
    }

    @Bean
    public PromptCatalog evaluationPromptCatalog() {
        return new PromptCatalog();
    }

    @Bean
    public RunService evaluationRunService(
        RunStore runs,
        DatasetLoader datasets,
        PromptCatalog prompts,
        EvaluationPromptSources promptSources,
        EvaluationProviders providers,
        EvaluationSettings settings
    ) {
        return new RunService(runs, datasets, prompts, promptSources.sources(), providers, settings,
            Clock.systemUTC());
    }

    /**
     * 평가 입력이 바뀐 배포 뒤 자동 평가. 꺼져 있으면 아무것도 하지 않는다. 데이터셋 버전을 따로 주지 않으면(0) 평가 화면과 같은
     * 목록 파일의 현재 버전을 쓴다.
     * 공급자 연결 코드는 가짜 모델로 지나가지 않으므로 빌드 때 넣은 소스 지문(CAREER_FORM_ADAPTER_DIGEST)으로 본다.
     */
    @Bean
    public EvaluationAutoRun evaluationAutoRun(
        RunService runs,
        RunStore store,
        EvaluationProviders providers,
        EvaluationSettings settings,
        DatasetLoader datasets,
        JsonMapper mapper,
        Validator validator,
        ProductParts parts,
        @Value("${career-form.evaluation.adapter-digest:}") String adapterDigest,
        @Value("${career-form.evaluation.auto-run.enabled:false}") boolean enabled,
        @Value("${career-form.evaluation.auto-run.dataset-id:generic-matching}") String datasetId,
        @Value("${career-form.evaluation.auto-run.dataset-version:0}") int configuredVersion,
        @Value("${career-form.evaluation.auto-run.repetitions:3}") int repetitions,
        @Value("${career-form.evaluation.auto-run.targets:}") List<String> targets
    ) {
        BehaviorFingerprint behavior = new BehaviorFingerprint(mapper, validator, parts);
        int datasetVersion = configuredVersion > 0 ? configuredVersion
            : datasets.names(datasetId).map(DatasetNames::currentVersion).orElse(0);
        return new EvaluationAutoRun(runs, store, providers,
            Settings.of(enabled, datasetId, datasetVersion, repetitions, targets), settings.codeVersion(), () -> {
                LoadedDataset dataset = datasets.load(datasetId, datasetVersion);
                return Map.of(
                    EvaluationAutoRun.BEHAVIOR, behavior.digest(dataset, settings.baseSettings().getOrDefault("section-concurrency", 3),
                        settings.baseSettings().getOrDefault("field-batch-size", 5)),
                    EvaluationAutoRun.PROMPT, runs.promptDigest(),
                    EvaluationAutoRun.SETTINGS, runs.settingsDigest(),
                    EvaluationAutoRun.PROVIDER, adapterDigest,
                    EvaluationAutoRun.DATASET, dataset.digest());
            });
    }

    /** 저장소에 담은 기준 기록을 넣고, 서버가 다 뜬 뒤 한 번 확인한다. 실패해도 서버 기동은 막지 않는다. */
    @EventListener(ApplicationReadyEvent.class)
    public void runEvaluationAfterDeploy(ApplicationReadyEvent event) {
        try {
            if (event.getApplicationContext().getEnvironment()
                .getProperty("career-form.evaluation.seed-records.enabled", Boolean.class, true)) {
                new EvaluationSeedRecords(event.getApplicationContext().getBean(MongoTemplate.class),
                    EvaluationSeedRecords.bundled()).insertMissing();
            }
        }
        catch (RuntimeException exception) {
            LoggerFactory.getLogger(EvaluationSeedRecords.class)
                .warn("EVALUATION_SEED_RECORDS_FAILED reason={}", exception.getClass().getSimpleName());
        }
        try {
            event.getApplicationContext().getBean(EvaluationAutoRun.class).runIfChanged();
        }
        catch (RuntimeException exception) {
            LoggerFactory.getLogger(EvaluationAutoRun.class)
                .warn("EVALUATION_AUTO_RUN_FAILED reason={}", exception.getClass().getSimpleName());
        }
    }

    @Bean
    public RescoringService evaluationRescoringService(
        RunStore runs,
        ResultStore results,
        ScoringStore scorings,
        DatasetLoader datasets
    ) {
        return new RescoringService(runs, results, scorings, datasets::load, Clock.systemUTC());
    }

    @Bean
    public RunDeletionService evaluationRunDeletionService(
        RunStore runs,
        ResultStore results,
        ScoringStore scorings,
        RecordNoteStore notes
    ) {
        return new RunDeletionService(runs, results, scorings, notes);
    }

    @Bean
    public RecordNoteStore evaluationRecordNoteStore(MongoTemplate mongo) {
        return new MongoRecordNoteStore(mongo, Clock.systemUTC());
    }

    @Bean
    public CallExecutor evaluationCallExecutor(
        JsonMapper mapper,
        Validator validator,
        EvaluationProviders providers,
        ProductParts parts
    ) {
        return new CallExecutor(new ServiceProductCallGateway(mapper, validator, providers, parts));
    }

    @Bean
    public ProductParts evaluationProductParts(
        FormAnalysisRouter router,
        SectionCategories categories,
        InteractionAliasMapper aliasMapper,
        FieldInteractionPolicy interactionPolicy,
        ProfileFields fields,
        Optional<ChoiceFieldSettings> productSettings,
        @Value("${career-form.analysis.jev.max-concurrent:10}") int maxConcurrent,
        @Value("${career-form.analysis.jev.timeout-ms:8000}") long permitTimeoutMs
    ) {
        return ProductParts.of(router, categories, aliasMapper, interactionPolicy, fields,
            (model, concurrency, batch) -> new ChoiceFieldAnalyzer(
                new ConcurrencyLimitedChoiceModel(model,
                    productSettings.map(ChoiceFieldSettings::permits)
                        .orElseGet(() -> ConcurrencyLimitedChoiceModel.permits(maxConcurrent)),
                    productSettings.map(ChoiceFieldSettings::permitTimeoutMs).orElse(permitTimeoutMs)),
                categories, fields, concurrency, batch, ChoiceAnswerCache.disabled()));
    }

    @Bean
    public EvaluationWorker evaluationWorker(
        RunStore runs,
        ResultStore results,
        DatasetLoader datasets,
        CallExecutor executor,
        PromptCatalog prompts,
        EvaluationPromptSources promptSources,
        EvaluationProviders providers,
        EvaluationSettings settings,
        @Value("${career-form.evaluation.lease:5m}") Duration lease
    ) {
        return new EvaluationWorker(runs, results, datasets, executor, prompts, promptSources.sources(), providers,
            settings.maxModelCallsPerRun(), Clock.systemUTC(), workerId(), lease);
    }

    @Bean
    public EvaluationSchedule evaluationSchedule(EvaluationWorker worker) {
        return new EvaluationSchedule(worker);
    }

    private static String workerId() {
        try {
            return InetAddress.getLocalHost().getHostName() + "-" + UUID.randomUUID();
        }
        catch (IOException exception) {
            return "worker-" + UUID.randomUUID();
        }
    }

    /**
     * 주기마다 처리할 실행이 있는지 보고 전용 스레드 하나에서 실행한다. 공용 스케줄러 스레드를 오래 잡지 않으며
     * 한 번에 실행 하나만 처리한다.
     */
    public static final class EvaluationSchedule implements AutoCloseable {
        private final EvaluationWorker worker;
        private final ExecutorService executor = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().name("evaluation-worker").daemon(true).factory());
        private final AtomicBoolean busy = new AtomicBoolean();

        EvaluationSchedule(EvaluationWorker worker) {
            this.worker = worker;
        }

        @Scheduled(fixedDelayString = "${career-form.evaluation.poll-interval:10s}")
        void poll() {
            if (busy.compareAndSet(false, true)) {
                executor.submit(() -> {
                    try {
                        while (worker.runOnce()) {
                            // 대기 중 실행이 남아 있으면 이어서 처리한다.
                        }
                    }
                    finally {
                        busy.set(false);
                    }
                });
            }
        }

        @Override
        public void close() {
            executor.shutdownNow();
        }
    }
}
