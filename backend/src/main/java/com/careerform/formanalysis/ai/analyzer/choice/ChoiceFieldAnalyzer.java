package com.careerform.formanalysis.ai.analyzer.choice;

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
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;

import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

import com.careerform.ai.model.AnalysisFailedException;
import com.careerform.ai.model.ChoiceModel;
import com.careerform.ai.model.ChoiceModel.Answers;
import com.careerform.ai.model.ChoiceModel.Judgement;
import com.careerform.ai.model.PromptSource;
import com.careerform.ai.model.TokenLimitExceededException;
import com.careerform.ai.policy.TokenLimitSplitter;
import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.common.domain.SectionCategories;
import com.careerform.formanalysis.common.domain.binding.DerivedRecipe;
import com.careerform.formanalysis.common.masking.RawLabelMask;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.FieldCandidate;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.FormControl;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.FormElement;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Item;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Option;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Section;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.SemanticContext;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.SemanticLabel;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.SemanticSource;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.generic.field.application.port.FieldAnalyzer;
import com.careerform.formanalysis.generic.field.domain.FieldMapping;
import com.careerform.formanalysis.generic.field.domain.FieldMappings;
import com.careerform.formanalysis.generic.field.domain.GenericProfileSemantics;
import com.careerform.formanalysis.generic.field.domain.binding.Binding;
import com.careerform.formanalysis.generic.field.domain.binding.DatePart;
import com.careerform.formanalysis.generic.field.domain.binding.DatePartBinding;
import com.careerform.formanalysis.generic.field.domain.binding.NameBinding;
import com.careerform.formanalysis.generic.field.domain.decision.Reason;

/**
 * 섹션 범주 키로 선택지를 좁혀 칸을 선택 모델 포트의 answer()로 매칭한다(공급자 중립).
 * 이 클래스는 질문 구성과 답 해석, 섹션 단위 병렬과 섹션 안 배치를 맡는다.
 * 토큰 초과 반분은 {@link TokenLimitSplitter}가, 답 저장은 {@link ChoiceAnswerCache}가 맡는다.
 */
@RequiredArgsConstructor
public final class ChoiceFieldAnalyzer implements FieldAnalyzer, PromptSource {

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
    private static final Logger log = LoggerFactory.getLogger(ChoiceFieldAnalyzer.class);
    private static final TokenLimitSplitter SPLITTER = new TokenLimitSplitter("GENERIC_FIELDS");

    private final ChoiceModel model;
    private final SectionCategories categories;
    private final ProfileFields fields;
    private final int sectionConcurrency;
    private final int fieldBatchSize;
    private final ChoiceAnswerCache answerCache;
    private final TimeBudget timeBudget;

    @Override
    public FieldMappings resolve(GenericFieldsRequest request) {
        List<SectionWork> works = planSections(request.sections());
        Map<Integer, Map<String, FieldMapping>> finished = new ConcurrentHashMap<>();
        AtomicInteger next = new AtomicInteger();
        AtomicInteger modelCalls = new AtomicInteger();
        runWorkers(Math.min(sectionConcurrency, works.size()), () -> {
            int index;
            while (!Thread.currentThread().isInterrupted() && (index = next.getAndIncrement()) < works.size()) {
                finished.put(index, resolveSection(works.get(index), modelCalls));
            }
        });
        Map<String, FieldMapping> mappings = new HashMap<>();
        int unfinished = 0;
        for (int index = 0; index < works.size(); index++) {
            Map<String, FieldMapping> section = finished.get(index);
            if (section == null) {
                unfinished++;
                section = unavailable(works.get(index));
            }
            mappings.putAll(section);
        }
        if (unfinished > 0) {
            log.warn("GENERIC_FIELDS_DEADLINE_EXCEEDED sections={} unfinished={}", works.size(), unfinished);
        }
        return new FieldMappings(mappings, modelCalls.get());
    }

    /** 질문이 하나라도 있는 섹션만 작업으로 만든다. 상위 섹션은 parentSectionId로 찾는다. */
    private List<SectionWork> planSections(List<Section> sections) {
        Map<String, Section> sectionsById = new HashMap<>();
        sections.forEach(section -> sectionsById.put(section.sectionId(), section));
        List<SectionWork> pending = new ArrayList<>();
        for (Section section : sections) {
            SectionWork work = plan(section, sectionsById.get(section.parentSectionId()));
            if (!work.questions().isEmpty()) {
                pending.add(work);
            }
        }
        return pending;
    }

    /**
     * 가상 스레드 workers개로 task를 돌리고 모두 끝나거나 시한이 될 때까지 기다린다. 호출한 스레드의 requestId를 넘긴다.
     * 시한이 되면 남은 작업자를 멈추라고 알리고 기다리지 않는다. task가 던진 예외는 기다린 뒤 그대로 다시 던진다.
     */
    private void runWorkers(int workers, Runnable task) {
        AtomicReference<RuntimeException> failure = new AtomicReference<>();
        Runnable withRequestId = withMdc("requestId", () -> {
            try {
                task.run();
            }
            catch (RuntimeException exception) {
                failure.compareAndSet(null, exception);
            }
        });
        ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
        try {
            List<Future<?>> running = new ArrayList<>();
            for (int worker = 0; worker < workers; worker++) {
                running.add(executor.submit(withRequestId));
            }
            long deadline = timeBudget.deadlineNanos();
            for (Future<?> worker : running) {
                if (!finishedBy(worker, deadline)) {
                    break;
                }
            }
        }
        finally {
            executor.shutdownNow();
        }
        RuntimeException failed = failure.get();
        if (failed != null) {
            throw failed;
        }
    }

    /** 지금 스레드의 MDC 값을 잡아 두고, task가 도는 동안만 그 값으로 바꿨다가 끝나면 원래 값으로 되돌린다. */
    private static Runnable withMdc(String key, Runnable task) {
        String captured = MDC.get(key);
        return () -> {
            String previous = MDC.get(key);
            putOrRemove(key, captured);
            try {
                task.run();
            }
            finally {
                putOrRemove(key, previous);
            }
        };
    }

    private static void putOrRemove(String key, String value) {
        if (value == null) MDC.remove(key);
        else MDC.put(key, value);
    }

    /**
     * 섹션 하나를 공급자에 묻는다. 캐시가 붙어 있으면 공급자에 보낼 내용의 키로 먼저 찾고, 모든 질문에 답을 받았을 때만
     * 넣는다. 공급자 실패나 토큰 한도로 답이 빠진 섹션을 넣으면 그 빈 결과가 기한까지 굳는다.
     * 폴백 모델이 묶음 하나라도 답한 섹션도 넣지 않는다. 넣으면 주 모델이 돌아온 뒤에도 폴백 답이 기한까지 나간다.
     * 시한이 지나 멈추라는 알림을 받으면 남은 묶음을 보내지 않는다. 응답은 이미 나갔다.
     */
    private Map<String, FieldMapping> resolveSection(SectionWork work, AtomicInteger modelCalls) {
        String cacheKey = answerCache.enabled()
            ? answerCache.key(model.model(), state(work, work.questions(), false), work.criteria())
            : null;
        Map<String, Judgement> cached = answerCache.find(cacheKey);
        Map<String, Judgement> answers = cached == null ? new HashMap<>() : cached;
        if (cached == null) {
            Set<String> answeredBy = new HashSet<>();
            try {
                for (int start = 0; start < work.questions().size(); start += fieldBatchSize) {
                    if (Thread.currentThread().isInterrupted()) {
                        return unavailable(work);
                    }
                    List<Question> batch = List.copyOf(work.questions()
                        .subList(start, Math.min(start + fieldBatchSize, work.questions().size())));
                    SPLITTER.ask(batch,
                        questions -> {
                            Answers reply = call(work, questions, state(work, work.questions(), false), modelCalls);
                            answeredBy.add(reply.provider());
                            return reply.judgements();
                        },
                        question -> {
                            Answers reply = askReduced(work, question, modelCalls);
                            answeredBy.add(reply.provider());
                            return reply.judgements();
                        },
                        answers);
                }
            }
            catch (AnalysisFailedException exception) {
                log.warn("GENERIC_FIELDS_SECTION_UNAVAILABLE reason={} fields={}",
                    exception.getClass().getSimpleName(), work.assignment().size());
                return unavailable(work);
            }
            boolean complete = work.questions().stream().allMatch(question -> answers.containsKey(question.id()));
            boolean byPrimary = answeredBy.stream().allMatch(model.provider()::equals);
            if (complete && byPrimary) {
                answerCache.store(cacheKey, answers);
            }
        }
        Map<String, FieldMapping> mappings = new LinkedHashMap<>();
        work.assignment().forEach((candidateId, questionId) -> {
            Judgement judgement = answers.get(questionId);
            if (judgement == null) {
                mappings.put(candidateId, new FieldMapping(null, 0.0, work.confirmed(), null));
                return;
            }
            String key = ChoiceModel.ABSTAIN.equals(judgement.choice()) ? null : judgement.choice();
            Binding binding = key == null ? null : work.bindings().get(key);
            if (binding != null && binding.nameRecipe().isPresent()) {
                key = null;
            }
            else if (binding != null && binding.datePart().isPresent()) {
                key = key.substring("DATE_PART:".length(), key.lastIndexOf(':'));
                if (!matchesDatePart(work.candidates().get(candidateId), binding.datePart().get())) {
                    key = null;
                    binding = null;
                }
            }
            mappings.put(candidateId, new FieldMapping(key, judgement.confidence(), work.confirmed(), null, binding));
        });
        return mappings;
    }

    /** 답을 받지 못한 섹션의 모든 칸을 분석 불가로 표시한다. */
    private static Map<String, FieldMapping> unavailable(SectionWork work) {
        Map<String, FieldMapping> unavailable = new LinkedHashMap<>();
        work.assignment().keySet().forEach(candidateId -> unavailable.put(candidateId,
            new FieldMapping(null, 0.0, work.confirmed(), Reason.LLM_UNAVAILABLE)));
        return unavailable;
    }

    /** 질문 하나로도 토큰 한도를 넘으면, 그 칸 하나만 담은 축소 state로 한 번만 다시 묻는다. 또 넘으면 답 없이 둔다. */
    private Answers askReduced(SectionWork work, Question question, AtomicInteger modelCalls) {
        log.warn("GENERIC_FIELDS_TOKEN_LIMIT_REDUCED_STATE_RETRY questions=1 stateFields=1");
        List<Question> single = List.of(question);
        try {
            return call(work, single, state(work, single, true), modelCalls);
        }
        catch (TokenLimitExceededException again) {
            log.warn("GENERIC_FIELDS_TOKEN_LIMIT_NULL_MAPPING questions=1");
            return Answers.of(model.provider(), Map.of());
        }
    }

    /** 공급자에 보낸 호출을 센다. 실패한 호출도 센다. */
    private Answers call(
        SectionWork work,
        List<Question> batch,
        Map<String, Object> state,
        AtomicInteger modelCalls
    ) {
        Map<String, ChoiceModel.Question> questions = new LinkedHashMap<>();
        batch.forEach(question -> questions.put(question.id(),
            ChoiceModel.Question.of(instructions(question.id()), work.criteria())));
        try {
            Answers answers = model.answer(state, questions);
            modelCalls.incrementAndGet();
            return answers;
        }
        catch (RuntimeException failed) {
            modelCalls.incrementAndGet();
            throw failed;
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
    public static Map<String, String> promptParts(ProfileFields fields) {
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

    /** 작업자가 시한 안에 끝났는지 알린다. 시한이 지났으면 기다리지 않는다. */
    private static boolean finishedBy(Future<?> worker, long deadlineNanos) {
        try {
            worker.get(deadlineNanos - System.nanoTime(), TimeUnit.NANOSECONDS);
            return true;
        }
        catch (TimeoutException exception) {
            return false;
        }
        catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("범용 칸 매칭이 중단되었습니다", exception);
        }
        catch (ExecutionException exception) {
            throw new IllegalStateException(exception.getCause());
        }
    }

    /**
     * 평가 실행용 배치 설정 사본. 모델과 선택지는 원본과 공유하고
     * 섹션 병렬 수와 배치 크기만 바꾼다. 섹션 답 캐시는 넘기지 않고 시한도 걸지 않는다.
     * 평가는 같은 입력을 되풀이해 공급자의 흔들림을 재므로 저장한 답이 나오면 안 된다.
     */
    public ChoiceFieldAnalyzer withBatching(int sectionConcurrency, int fieldBatchSize) {
        return new ChoiceFieldAnalyzer(model, categories, fields, sectionConcurrency, fieldBatchSize,
            ChoiceAnswerCache.disabled(), TimeBudget.unlimited());
    }

    /**
     * 평가 실행용 공급자 사본. 질문 구성과 배치는 원본과 같고 모델 호출만 {@code model}로 보낸다.
     * 섹션 답 캐시는 넘기지 않는다.
     */
    public ChoiceFieldAnalyzer withModel(ChoiceModel model, int sectionConcurrency, int fieldBatchSize) {
        return new ChoiceFieldAnalyzer(model, categories, fields, sectionConcurrency, fieldBatchSize,
            ChoiceAnswerCache.disabled(), TimeBudget.unlimited());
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
}
