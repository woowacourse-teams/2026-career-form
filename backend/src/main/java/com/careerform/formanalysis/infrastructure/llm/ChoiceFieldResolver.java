package com.careerform.formanalysis.infrastructure.llm;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Component;

import com.careerform.formanalysis.api.dto.request.GenericFieldsRequest.SemanticContext;
import com.careerform.formanalysis.application.port.model.ChoiceModel;
import com.careerform.formanalysis.domain.GenericProfileSemantics;
import com.careerform.formanalysis.application.port.model.PromptSource;
import com.careerform.formanalysis.domain.masking.RawLabelMask;
import com.careerform.formanalysis.domain.SectionCategories;
import com.careerform.formanalysis.domain.SupportedProfileFields;
import com.careerform.formanalysis.application.port.model.ChoiceModel.Judgement;
import com.careerform.formanalysis.application.port.FieldMappingResolver.DerivedRecipe;
import com.careerform.formanalysis.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.api.dto.request.GenericFieldsRequest.FieldCandidate;
import com.careerform.formanalysis.api.dto.request.GenericFieldsRequest.FormControl;
import com.careerform.formanalysis.api.dto.request.GenericFieldsRequest.FormElement;
import com.careerform.formanalysis.api.dto.request.GenericFieldsRequest.Item;
import com.careerform.formanalysis.api.dto.request.GenericFieldsRequest.Option;
import com.careerform.formanalysis.api.dto.request.GenericFieldsRequest.Section;
import com.careerform.formanalysis.api.dto.request.GenericFieldsRequest.SemanticLabel;
import com.careerform.formanalysis.api.dto.request.GenericFieldsRequest.SemanticSource;
import com.careerform.formanalysis.exception.ResolverException;
import com.careerform.formanalysis.exception.TokenLimitExceeded;
import com.careerform.formanalysis.api.dto.response.GenericFieldsResponse.Binding;
import com.careerform.formanalysis.api.dto.response.GenericFieldsResponse.DatePart;
import com.careerform.formanalysis.api.dto.response.GenericFieldsResponse.DatePartBinding;
import com.careerform.formanalysis.api.dto.response.GenericFieldsResponse.NameBinding;
import com.careerform.formanalysis.api.dto.response.GenericFieldsResponse.Reason;
import com.careerform.formanalysis.config.InteractionProviderConditions;
import com.careerform.formanalysis.config.InteractionProviderConditions.JevClient;

/**
 * 섹션 범주 키로 선택지를 좁혀 칸을 선택 모델 포트의 answer()로 매칭한다(공급자 중립).
 * 섹션 단위 제한 병렬, 섹션 안 배치, 토큰 초과 반분 재시도, 서버 전체 동시 호출 상한을 이 클래스 안에서만 처리한다.
 */
@Component
@Conditional(JevClient.class)
public final class ChoiceFieldResolver implements PromptSource {

    public static final String ABSTAIN_CRITERION =
        "No supported unambiguous applicant profile field, or insufficient de-identified meaning.";
    private static final String ENGLISH_NAME_GUIDANCE =
        "English name fields: a field asking for one complete applicant name takes the full-name recipe whose "
            + "order is explicitly supported by englishNameOrderEvidence: GIVEN_FIRST or FAMILY_FIRST. "
            + "This finite observation preserves explicit fixed statements, or the one-order standard Hong Gildong "
            + "example, lost by vocabulary projection; "
            + "the order of words in sanitized labels is not ordering evidence. If evidence is absent or CONFLICT, "
            + "choose ABSTAIN for a whole-name target; never assume an order or choose one partial name instead. "
            + "A field that asks "
            + "only for the family name or only for the given name takes that single name field. Only fields of "
            + "the same section's direct fields or the same repeated Item row are siblings; do not pair names "
            + "across rows or sections. Field count alone does not distinguish a whole name from a partial name.";
    public static final String ENGLISH_FAMILY_ONLY_CRITERION = "Applicant profile field personal.personal.englishFamilyName"
        + "; choose it only for a field that asks for the family name alone";
    public static final String ENGLISH_GIVEN_ONLY_CRITERION = "Applicant profile field personal.personal.englishGivenName"
        + "; choose it only for a field that asks for the given name alone";
    public static final String ENGLISH_GIVEN_FIRST_CRITERION =
        "Whole English name, only with explicit GIVEN_FIRST evidence; otherwise ABSTAIN.";
    public static final String ENGLISH_FAMILY_FIRST_CRITERION =
        "Whole English name, only with explicit FAMILY_FIRST evidence; otherwise ABSTAIN.";
    private static final List<String> NAME_RECIPES =
        List.of("KOREAN_FULL_NAME", "ENGLISH_FULL_NAME_GIVEN_FIRST", "ENGLISH_FULL_NAME_FAMILY_FIRST");
    private static final Logger log = LoggerFactory.getLogger(ChoiceFieldResolver.class);

    private final ChoiceModel client;
    private final SupportedProfileFields fields;
    private final SectionCategories categories;
    private final int sectionConcurrency;
    private final int fieldBatchSize;
    private final Semaphore permits;
    private final long permitTimeoutMs;
    private final SectionAnswerCache answerCache;

    /** Spring이 만드는 운영 분석기. 섹션 답 캐시는 여기에서만 붙는다. */
    @Autowired
    public ChoiceFieldResolver(
        ChoiceModel client,
        SupportedProfileFields fields,
        SectionCategories categories,
        @Value("${career-form.analysis.jev.section-concurrency:3}") int sectionConcurrency,
        @Value("${career-form.analysis.jev.field-batch-size:5}") int fieldBatchSize,
        @Value("${career-form.analysis.jev.max-concurrent:10}") int maxConcurrent,
        @Value("${career-form.analysis.jev.timeout-ms:8000}") long permitTimeoutMs,
        SectionAnswerCache answerCache
    ) {
        this(client, fields, categories, sectionConcurrency, fieldBatchSize, permits(maxConcurrent), permitTimeoutMs,
            answerCache);
    }

    /** 캐시 없이 만든다. 평가 조립과 테스트가 쓴다. */
    public ChoiceFieldResolver(
        ChoiceModel client,
        SupportedProfileFields fields,
        SectionCategories categories,
        int sectionConcurrency,
        int fieldBatchSize,
        int maxConcurrent,
        long permitTimeoutMs
    ) {
        this(client, fields, categories, sectionConcurrency, fieldBatchSize, permits(maxConcurrent), permitTimeoutMs);
    }

    public ChoiceFieldResolver(
        ChoiceModel client,
        SupportedProfileFields fields,
        SectionCategories categories,
        int sectionConcurrency,
        int fieldBatchSize,
        Semaphore permits,
        long permitTimeoutMs
    ) {
        this(client, fields, categories, sectionConcurrency, fieldBatchSize, permits, permitTimeoutMs,
            SectionAnswerCache.disabled());
    }

    public ChoiceFieldResolver(
        ChoiceModel client,
        SupportedProfileFields fields,
        SectionCategories categories,
        int sectionConcurrency,
        int fieldBatchSize,
        Semaphore permits,
        long permitTimeoutMs,
        SectionAnswerCache answerCache
    ) {
        if (sectionConcurrency < 1 || fieldBatchSize < 1 || fieldBatchSize > 128 || permitTimeoutMs < 0) {
            throw new IllegalStateException("Invalid generic field analysis configuration");
        }
        this.client = client;
        this.fields = fields;
        this.categories = categories;
        this.sectionConcurrency = sectionConcurrency;
        this.fieldBatchSize = fieldBatchSize;
        this.permits = permits;
        this.permitTimeoutMs = permitTimeoutMs;
        this.answerCache = answerCache;
    }

    /**
     * 평가 실행용 배치 설정 사본. 클라이언트, 선택지, 서버 전체 동시 호출 상한(같은 Semaphore)과
     * 대기 시간은 원본과 공유하고 섹션 병렬 수와 배치 크기만 바꾼다. 섹션 답 캐시는 넘기지 않는다.
     * 평가는 같은 입력을 되풀이해 공급자의 흔들림을 재므로 저장한 답이 나오면 안 된다.
     */
    public ChoiceFieldResolver withBatching(int sectionConcurrency, int fieldBatchSize) {
        return new ChoiceFieldResolver(client, fields, categories, sectionConcurrency, fieldBatchSize, permits,
            permitTimeoutMs);
    }

    /**
     * 평가 실행용 공급자 사본. 질문 구성, 배치, 동시 호출 상한(같은 Semaphore)과 대기 시간은 원본과 같고
     * 모델 호출만 {@code model}로 보낸다. 섹션 답 캐시는 넘기지 않는다.
     */
    public ChoiceFieldResolver withModel(ChoiceModel model, int sectionConcurrency, int fieldBatchSize) {
        return new ChoiceFieldResolver(model, fields, categories, sectionConcurrency, fieldBatchSize, permits,
            permitTimeoutMs);
    }

    public record Mapping(
        String profileFieldKey,
        double confidence,
        boolean categoryConfirmed,
        Reason reason,
        Binding binding
    ) {

        public Mapping(String profileFieldKey, double confidence, boolean categoryConfirmed, Reason reason) {
            this(profileFieldKey, confidence, categoryConfirmed, reason, null);
        }
    }

    public record Resolution(Map<String, Mapping> mappings, int modelCalls) {

        public Resolution {
            mappings = Map.copyOf(mappings);
        }

        /** 모델에 묻지 않았다. 답이 없고 호출은 0회다. */
        public static Resolution empty() {
            return new Resolution(Map.of(), 0);
        }
    }

    public Resolution resolve(GenericFieldsRequest request) {
        Map<String, Section> sectionsById = new HashMap<>();
        request.sections().forEach(section -> sectionsById.put(section.sectionId(), section));
        ConcurrentLinkedQueue<SectionWork> queue = new ConcurrentLinkedQueue<>();
        for (Section section : request.sections()) {
            SectionWork work = plan(section, sectionsById.get(section.parentSectionId()));
            if (!work.questions().isEmpty()) {
                queue.add(work);
            }
        }
        Map<String, Mapping> mappings = new ConcurrentHashMap<>();
        AtomicInteger modelCalls = new AtomicInteger();
        int workers = Math.min(sectionConcurrency, queue.size());
        String requestId = MDC.get("requestId");
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<?>> running = new ArrayList<>();
            for (int worker = 0; worker < workers; worker++) {
                running.add(executor.submit(() -> {
                    String previous = MDC.get("requestId");
                    try {
                        if (requestId == null) MDC.remove("requestId");
                        else MDC.put("requestId", requestId);
                        SectionWork next;
                        while ((next = queue.poll()) != null) {
                            mappings.putAll(resolveSection(next, modelCalls));
                        }
                    }
                    finally {
                        if (previous == null) MDC.remove("requestId");
                        else MDC.put("requestId", previous);
                    }
                }));
            }
            for (Future<?> future : running) {
                await(future);
            }
        }
        return new Resolution(mappings, modelCalls.get());
    }

    /**
     * 섹션 하나를 공급자에 묻는다. 캐시가 붙어 있으면 공급자에 보낼 내용의 키로 먼저 찾고, 모든 질문에 답을 받았을 때만
     * 넣는다. 공급자 실패, 허가 대기 초과, 토큰 한도로 답이 빠진 섹션을 넣으면 그 빈 결과가 기한까지 굳는다.
     */
    private Map<String, Mapping> resolveSection(SectionWork work, AtomicInteger modelCalls) {
        String cacheKey = answerCache.enabled()
            ? answerCache.key(client.model(), state(work, work.questions(), false), work.criteria())
            : null;
        Map<String, Judgement> cached = answerCache.find(cacheKey);
        Map<String, Judgement> answers = cached == null ? new HashMap<>() : cached;
        if (cached == null) {
            try {
                for (int start = 0; start < work.questions().size(); start += fieldBatchSize) {
                    List<Question> batch = List.copyOf(work.questions()
                        .subList(start, Math.min(start + fieldBatchSize, work.questions().size())));
                    ask(work, batch, answers, modelCalls);
                }
            }
            catch (ResolverException | PermitUnavailable exception) {
                log.warn("GENERIC_FIELDS_SECTION_UNAVAILABLE reason={} fields={}",
                    exception.getClass().getSimpleName(), work.assignment().size());
                Map<String, Mapping> unavailable = new LinkedHashMap<>();
                work.assignment().keySet().forEach(candidateId -> unavailable.put(candidateId,
                    new Mapping(null, 0.0, work.confirmed(), Reason.LLM_UNAVAILABLE)));
                return unavailable;
            }
            if (work.questions().stream().allMatch(question -> answers.containsKey(question.id()))) {
                answerCache.store(cacheKey, answers);
            }
        }
        Map<String, Mapping> mappings = new LinkedHashMap<>();
        work.assignment().forEach((candidateId, questionId) -> {
            Judgement judgement = answers.get(questionId);
            if (judgement == null) {
                mappings.put(candidateId, new Mapping(null, 0.0, work.confirmed(), null));
                return;
            }
            String key = ChoiceModel.ABSTAIN.equals(judgement.choice()) ? null : judgement.choice();
            Binding binding = key == null ? null : work.bindings().get(key);
            if (binding instanceof NameBinding) {
                key = null;
            }
            else if (binding instanceof DatePartBinding date) {
                key = key.substring("DATE_PART:".length(), key.lastIndexOf(':'));
                if (!matchesDatePart(work.candidates().get(candidateId), date.part())) {
                    key = null;
                    binding = null;
                }
            }
            mappings.put(candidateId, new Mapping(key, judgement.confidence(), work.confirmed(), null, binding));
        });
        return mappings;
    }

    /** 토큰 한도를 넘으면 배치를 반으로 나누고, 질문 1개도 넘으면 축소 state로 1회만 다시 묻는다. */
    private void ask(
        SectionWork work,
        List<Question> batch,
        Map<String, Judgement> answers,
        AtomicInteger modelCalls
    ) {
        try {
            answers.putAll(call(work, batch, state(work, work.questions(), false), modelCalls));
        }
        catch (TokenLimitExceeded exceeded) {
            if (batch.size() > 1) {
                int half = (batch.size() + 1) / 2;
                log.warn("GENERIC_FIELDS_TOKEN_LIMIT_SPLIT questions={} halves={}+{}",
                    batch.size(), half, batch.size() - half);
                ask(work, batch.subList(0, half), answers, modelCalls);
                ask(work, batch.subList(half, batch.size()), answers, modelCalls);
                return;
            }
            log.warn("GENERIC_FIELDS_TOKEN_LIMIT_REDUCED_STATE_RETRY questions=1 stateFields=1");
            try {
                answers.putAll(call(work, batch, state(work, batch, true), modelCalls));
            }
            catch (TokenLimitExceeded again) {
                log.warn("GENERIC_FIELDS_TOKEN_LIMIT_NULL_MAPPING questions=1");
            }
        }
    }

    private Map<String, Judgement> call(
        SectionWork work,
        List<Question> batch,
        Map<String, Object> state,
        AtomicInteger modelCalls
    ) {
        Map<String, ChoiceModel.Question> questions = new LinkedHashMap<>();
        batch.forEach(question -> questions.put(question.id(),
            ChoiceModel.Question.of(instructions(question.id()), work.criteria())));
        try {
            if (!permits.tryAcquire(permitTimeoutMs, TimeUnit.MILLISECONDS)) {
                throw new PermitUnavailable();
            }
        }
        catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new PermitUnavailable();
        }
        try {
            modelCalls.incrementAndGet();
            return client.answer(state, questions);
        }
        finally {
            permits.release();
        }
    }

    public static String fullNameCriterion(String recipe) {
        return "Explicit combined full-name target using this exact order: " + recipe;
    }

    public static String datePartCriterion(String key, DatePart part) {
        return "Select only the " + part + " component of applicant date field " + key;
    }

    @Override
    public String promptSourceId() {
        return "generic-fields";
    }

    @Override
    public Map<String, String> promptParts() {
        return promptParts(fields);
    }

    /** 평가와 호출 추적이 실제 질문에 쓰는 고정 문구를 함께 읽는다. */
    public static Map<String, String> promptParts(SupportedProfileFields fields) {
        Map<String, String> parts = new TreeMap<>();
        parts.put("instructions", instructions(QUESTION_ID_PLACEHOLDER));
        parts.put("confusionBoundaries", fields.promptGuidance());
        parts.put("englishNameGuidance", ENGLISH_NAME_GUIDANCE);
        parts.put("criterion.ABSTAIN", ABSTAIN_CRITERION);
        parts.put("criterion.englishFamilyName.alone", ENGLISH_FAMILY_ONLY_CRITERION);
        parts.put("criterion.englishGivenName.alone", ENGLISH_GIVEN_ONLY_CRITERION);
        parts.put("criterion.ENGLISH_FULL_NAME_GIVEN_FIRST.evidence", ENGLISH_GIVEN_FIRST_CRITERION);
        parts.put("criterion.ENGLISH_FULL_NAME_FAMILY_FIRST.evidence", ENGLISH_FAMILY_FIRST_CRITERION);
        NAME_RECIPES.forEach(recipe -> parts.put("criterion." + recipe, fullNameCriterion(recipe)));
        for (String key : fields.keys()) {
            parts.put("criterion." + key, GenericProfileSemantics.describe(key));
            if (fields.isDateField(key)) {
                for (DatePart part : DatePart.values()) {
                    parts.put("criterion.DATE_PART:" + key + ":" + part, datePartCriterion(key, part));
                }
            }
        }
        return parts;
    }

    public static String instructions(String questionId) {
        return "Map fields." + questionId + " of this job application form section to exactly one applicant "
            + "profile field using its de-identified observation, the section context and confusionBoundaries. "
            + "Choose ABSTAIN for absent or ambiguous evidence. Do not split full names or invent values. "
            + "For an explicit combined full-name target choose the offered name recipe with the required order.";
    }

    private Map<String, Object> state(SectionWork work, List<Question> included, boolean reduced) {
        Map<String, Object> section = new LinkedHashMap<>(work.context());
        if (reduced) {
            section.remove("parent");
        }
        Map<String, Object> observed = new LinkedHashMap<>();
        included.forEach(question -> observed.put(question.id(), question.observation()));
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("section", section);
        state.put("fields", observed);
        state.put("confusionBoundaries", work.nameGuidance().isEmpty()
            ? fields.promptGuidance()
            : fields.promptGuidance() + "\n" + work.nameGuidance());
        return state;
    }

    private SectionWork plan(Section section, Section parent) {
        String category = section.category();
        boolean confirmed = categories.contains(category)
            && !SectionCategories.MIXED.equals(category)
            && !SectionCategories.ABSTAIN.equals(category);
        List<String> keys = confirmed
            ? recordKeys(categories.keysOf(category), section.recordSectionId())
            : fields.keys().stream()
                .filter(key -> !SectionCategories.NONE.equals(SectionCategories.categoryOf(key)))
                .toList();
        Map<String, String> criteria = new LinkedHashMap<>();
        keys.forEach(key -> criteria.put(key, GenericProfileSemantics.describe(key)));
        Map<String, Binding> bindings = new LinkedHashMap<>();
        if (keys.containsAll(List.of("personal.personal.koreanFamilyName", "personal.personal.koreanGivenName"))) {
            bindings.put("KOREAN_FULL_NAME", new NameBinding(DerivedRecipe.KOREAN_FULL_NAME));
        }
        if (keys.containsAll(List.of("personal.personal.englishFamilyName", "personal.personal.englishGivenName"))) {
            bindings.put("ENGLISH_FULL_NAME_GIVEN_FIRST", new NameBinding(DerivedRecipe.ENGLISH_FULL_NAME_GIVEN_FIRST));
            bindings.put("ENGLISH_FULL_NAME_FAMILY_FIRST", new NameBinding(DerivedRecipe.ENGLISH_FULL_NAME_FAMILY_FIRST));
        }
        String nameGuidance = "";
        if (bindings.containsKey("ENGLISH_FULL_NAME_GIVEN_FIRST")) {
            criteria.put("personal.personal.englishFamilyName", ENGLISH_FAMILY_ONLY_CRITERION);
            criteria.put("personal.personal.englishGivenName", ENGLISH_GIVEN_ONLY_CRITERION);
            nameGuidance = ENGLISH_NAME_GUIDANCE;
        }
        bindings.keySet().forEach(recipe -> criteria.put(recipe, fullNameCriterion(recipe)));
        if (!nameGuidance.isEmpty()) {
            criteria.put("ENGLISH_FULL_NAME_GIVEN_FIRST", ENGLISH_GIVEN_FIRST_CRITERION);
            criteria.put("ENGLISH_FULL_NAME_FAMILY_FIRST", ENGLISH_FAMILY_FIRST_CRITERION);
        }
        keys.stream().filter(fields::isDateField).forEach(key -> {
            for (DatePart part : DatePart.values()) {
                String id = "DATE_PART:" + key + ":" + part;
                bindings.put(id, new DatePartBinding(part));
                criteria.put(id, datePartCriterion(key, part));
            }
        });
        criteria.put(ChoiceModel.ABSTAIN, ABSTAIN_CRITERION);

        Map<String, Object> context = new LinkedHashMap<>();
        text(context, "label", section.displayName());
        if (confirmed) {
            context.put("category", category);
        }
        if (parent != null) {
            Map<String, Object> parentContext = new LinkedHashMap<>();
            text(parentContext, "label", parent.displayName());
            context.put("parent", parentContext);
        }

        boolean extended = confirmed && GenericProfileSemantics.extendsVocabulary(category);
        List<Question> questions = new ArrayList<>();
        Map<String, String> assignment = new LinkedHashMap<>();
        for (FieldCandidate field : section.fields()) {
            assignment.put(field.candidateId(), add(questions, observation(field, -1, extended)));
        }
        if (section.items() != null) {
            Map<String, List<String>> askedRows = new HashMap<>();
            for (int row = 0; row < section.items().size(); row++) {
                Item item = section.items().get(row);
                String fingerprint = fingerprint(item, extended);
                List<String> asked = askedRows.get(fingerprint);
                if (asked != null) {
                    for (int index = 0; index < item.fields().size(); index++) {
                        assignment.put(item.fields().get(index).candidateId(), asked.get(index));
                    }
                    continue;
                }
                List<String> ids = new ArrayList<>();
                for (FieldCandidate field : item.fields()) {
                    String id = add(questions, observation(field, row, extended));
                    ids.add(id);
                    assignment.put(field.candidateId(), id);
                }
                askedRows.put(fingerprint, ids);
            }
        }
        Map<String, FieldCandidate> candidates = new HashMap<>();
        section.fields().forEach(field -> candidates.put(field.candidateId(), field));
        if (section.items() != null) {
            section.items().forEach(item -> item.fields().forEach(field -> candidates.put(field.candidateId(), field)));
        }
        return new SectionWork(confirmed, Map.copyOf(criteria), context, List.copyOf(questions), assignment,
            Map.copyOf(bindings), candidates, nameGuidance);
    }

    /**
     * 확정 범주 안에서 프로필 구조로 정해진 단일 기록(키의 두 번째 마디)만 후보로 남긴다.
     * 힌트가 없거나 어떤 키와도 맞지 않으면 범주 키를 그대로 둔다.
     */
    private static List<String> recordKeys(List<String> keys, String recordSectionId) {
        if (recordSectionId == null) {
            return keys;
        }
        List<String> narrowed = keys.stream()
            .filter(key -> {
                String[] parts = key.split("\\.");
                return parts.length > 2 && parts[1].equals(recordSectionId);
            })
            .toList();
        return narrowed.isEmpty() ? keys : narrowed;
    }

    private static boolean matchesDatePart(FieldCandidate candidate, DatePart part) {
        if (candidate.element() != FormElement.SELECT
            || candidate.control() != FormControl.SELECT || candidate.options() == null) {
            return false;
        }
        List<String> options = candidate.options().stream().map(Option::displayName)
            .filter(Objects::nonNull).map(String::trim)
            .filter(label -> !label.isEmpty() && !label.matches("선택(?:하세요)?")).toList();
        if (options.isEmpty()) {
            return false;
        }
        long matching = options.stream().filter(label -> {
            if (part == DatePart.YEAR) {
                return label.matches("[1-9][0-9]{3}");
            }
            String suffix = part == DatePart.MONTH ? "월" : "일";
            if (!label.matches("[0-9]{1,2}" + suffix + "?")) {
                return false;
            }
            int number = Integer.parseInt(label.replace(suffix, ""));
            return number >= 1 && number <= (part == DatePart.MONTH ? 12 : 31);
        }).count();
        return part == DatePart.YEAR ? matching * 2 > options.size() : matching == options.size();
    }

    private static String add(List<Question> questions, Map<String, Object> observation) {
        String id = "field_" + questions.size();
        questions.add(new Question(id, observation));
        return id;
    }

    /** 행 번호와 후보 id를 뺀 라벨·칸 종류 순서. 같으면 같은 구조의 반복 행으로 본다. */
    private static String fingerprint(Item item, boolean extended) {
        List<String> parts = new ArrayList<>();
        parts.add(String.valueOf(item.itemGroupId()));
        for (FieldCandidate field : item.fields()) {
            Map<String, Object> observation = observation(field, -1, extended);
            observation.remove("repeat");
            parts.add(observation.toString());
        }
        return String.join("\u0001", parts);
    }

    private static Map<String, Object> observation(FieldCandidate field, int row, boolean extended) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (row >= 0) {
            result.put("rowIndex", row);
        }
        put(result, "label", GenericProfileSemantics.project(field.displayName(), extended));
        put(result, "placeholder", GenericProfileSemantics.project(field.placeholder(), extended));
        String orderEvidence = englishNameOrderEvidence(field);
        if (orderEvidence != null) {
            result.put("englishNameOrderEvidence", orderEvidence);
        }
        result.put("element", field.element());
        result.put("control", field.control());
        result.put("visibility", field.visibility());
        SemanticContext context = field.semanticContext();
        if (context != null) {
            if (context.labels() != null) {
                List<String> labels = context.labels().stream()
                    .map(label -> GenericProfileSemantics.project(label.text(), extended))
                    .filter(Objects::nonNull).distinct().toList();
                if (!labels.isEmpty()) {
                    result.put("labels", labels);
                    result.put("labelSources", context.labels().stream()
                        .filter(label -> GenericProfileSemantics.project(label.text(), extended) != null)
                        .map(SemanticLabel::source).distinct().toList());
                }
            }
            if (context.inputType() != null) {
                result.put("inputType", context.inputType());
            }
            if (context.inputMode() != null) {
                result.put("inputMode", context.inputMode());
            }
            if (context.autocomplete() != null) {
                result.put("autocomplete", context.autocomplete());
            }
            if (context.required() != null) {
                result.put("required", context.required());
            }
            if (context.multiple() != null) {
                result.put("multiple", context.multiple());
            }
            if (context.maxLength() != null) {
                result.put("maxLength", context.maxLength());
            }
            if (context.repeat() != null) {
                result.put("repeat", Map.of("rowIndex", context.repeat().rowIndex()));
            }
        }
        if (field.options() != null) {
            result.put("options", field.options().stream()
                .map(option -> RawLabelMask.mask(option.displayName()))
                .filter(Objects::nonNull).distinct().toList());
        }
        return result;
    }

    /**
     * Preserve only explicit, complete fixed ordering statements, never their raw text or arbitrary token order.
     * Without such a statement, the standard Hong Gildong example shown in one order is that order; mixed orders
     * conflict and any other example name is no evidence.
     */
    private static String englishNameOrderEvidence(FieldCandidate field) {
        List<String> statements = new ArrayList<>();
        statements.add(field.displayName());
        statements.add(field.placeholder());
        if (field.semanticContext() != null && field.semanticContext().labels() != null) {
            field.semanticContext().labels().stream()
                .filter(label -> label.source() != SemanticSource.LEGEND
                    && label.source() != SemanticSource.SECTION_HEADING)
                .forEach(label -> statements.add(label.text()));
        }
        Set<String> orders = new HashSet<>();
        Set<String> examples = new HashSet<>();
        for (String statement : statements) {
            if (statement == null) {
                continue;
            }
            String normalized = Normalizer.normalize(statement, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
            String wrapper = "(?:(?:english )?full name(?:\\s*:\\s*|\\s*\\(\\s*))?";
            if (normalized.matches(wrapper
                + "(?:given name then family name|given name first,? family name last)\\)?")) {
                orders.add("GIVEN_FIRST");
            }
            else if (normalized.matches(wrapper
                + "(?:family name then given name|family name first,? given name last)\\)?")) {
                orders.add("FAMILY_FIRST");
            }
            if (HONG_FAMILY_FIRST.matcher(normalized).find()) {
                examples.add("FAMILY_FIRST");
            }
            if (HONG_GIVEN_FIRST.matcher(normalized).find()) {
                examples.add("GIVEN_FIRST");
            }
        }
        Set<String> evidence = orders.isEmpty() ? examples : orders;
        return evidence.size() > 1 ? "CONFLICT" : evidence.stream().findFirst().orElse(null);
    }

    private static final Pattern HONG_FAMILY_FIRST =
        Pattern.compile("(?<![a-z])hong\\s*,?\\s*gil[\\s-]?dong(?![a-z])");
    private static final Pattern HONG_GIVEN_FIRST =
        Pattern.compile("(?<![a-z])gil[\\s-]?dong\\s*,?\\s*hong(?![a-z])");

    private static void put(Map<String, Object> target, String key, String safe) {
        if (safe != null) {
            target.put(key, safe);
        }
    }

    private static void text(Map<String, Object> target, String key, String raw) {
        String safe = RawLabelMask.mask(raw);
        if (safe != null) {
            target.put(key, safe);
        }
    }

    private static void await(Future<?> future) {
        try {
            future.get();
        }
        catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("범용 칸 매칭이 중단되었습니다", exception);
        }
        catch (ExecutionException exception) {
            if (exception.getCause() instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw new IllegalStateException(exception.getCause());
        }
    }

    private static Semaphore permits(int maxConcurrent) {
        if (maxConcurrent < 1) {
            throw new IllegalStateException("Invalid generic field analysis configuration");
        }
        return new Semaphore(maxConcurrent, true);
    }

    private record Question(String id, Map<String, Object> observation) {
    }

    private record SectionWork(
        boolean confirmed,
        Map<String, String> criteria,
        Map<String, Object> context,
        List<Question> questions,
        Map<String, String> assignment,
        Map<String, Binding> bindings,
        Map<String, FieldCandidate> candidates,
        String nameGuidance
    ) {
    }

    /** 서버 전체 동시 호출 상한 대기가 timeout을 넘었다. 값이나 응답 본문을 담지 않는다. */
    private static final class PermitUnavailable extends RuntimeException {

        PermitUnavailable() {
            super("모델 동시 호출 상한 대기 시간을 넘었습니다", null, false, false);
        }
    }
}
