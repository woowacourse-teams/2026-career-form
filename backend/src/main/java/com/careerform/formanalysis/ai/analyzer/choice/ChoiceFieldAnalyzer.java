package com.careerform.formanalysis.ai.analyzer.choice;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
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
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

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
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.FieldCandidate;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.FormControl;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.FormElement;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Item;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Option;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Section;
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
import com.careerform.formanalysis.generic.field.domain.signature.FieldAppearance;
import com.careerform.formanalysis.generic.field.domain.signature.SectionContext;

/**
 * 섹션 범주 키로 선택지를 좁혀 칸을 선택 모델 포트의 answer()로 매칭한다(공급자 중립).
 * 이 클래스는 질문 구성과 답 해석, 섹션 단위 병렬과 섹션 안 배치를 맡는다.
 * 토큰 초과 반분은 {@link TokenLimitSplitter}가 맡는다. 답은 저장해 두지 않고 요청마다 공급자에 묻는다.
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
    private final TimeBudget timeBudget;

    @Override
    public FieldMappings resolve(GenericFieldsRequest request) {
        return resolveUndecided(request, Set.of());
    }

    @Override
    public FieldMappings resolveUndecided(GenericFieldsRequest request, Set<String> decidedCandidateIds) {
        List<SectionWork> works = planSections(request.sections(), decidedCandidateIds);
        Map<Integer, SectionAnswer> finished = new ConcurrentHashMap<>();
        AtomicInteger next = new AtomicInteger();
        CallLog calls = new CallLog();
        runWorkers(Math.min(sectionConcurrency, works.size()), () -> {
            int index;
            while (!Thread.currentThread().isInterrupted() && (index = next.getAndIncrement()) < works.size()) {
                finished.put(index, resolveSection(works.get(index), calls));
            }
        });
        Map<String, FieldMapping> mappings = new HashMap<>();
        Set<String> completeSections = new HashSet<>();
        int unfinished = 0;
        for (int index = 0; index < works.size(); index++) {
            SectionAnswer section = finished.get(index);
            if (section == null) {
                unfinished++;
                section = SectionAnswer.unavailable(works.get(index));
            }
            mappings.putAll(section.mappings());
            if (section.complete()) {
                completeSections.add(works.get(index).sectionId());
            }
        }
        if (unfinished > 0) {
            log.warn("GENERIC_FIELDS_DEADLINE_EXCEEDED sections={} unfinished={}", works.size(), unfinished);
        }
        return new FieldMappings(mappings, calls.count(), completeSections, calls.failed() || unfinished > 0);
    }

    /** 질문이 하나라도 있는 섹션만 작업으로 만든다. 상위 섹션은 parentSectionId로 찾는다. */
    private List<SectionWork> planSections(List<Section> sections, Set<String> decidedCandidateIds) {
        Map<String, Section> sectionsById = new HashMap<>();
        sections.forEach(section -> sectionsById.put(section.sectionId(), section));
        List<SectionWork> pending = new ArrayList<>();
        for (Section section : sections) {
            SectionWork work = plan(section, sectionsById.get(section.parentSectionId()), decidedCandidateIds);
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
     * 섹션 하나를 공급자에 묻는다. 시한이 지나 멈추라는 알림을 받으면 남은 묶음을 보내지 않는다. 응답은 이미 나갔다.
     * 이미 답이 정해진 칸의 질문은 묻지 않는다. 물은 질문에 주 공급자가 모두 답했을 때만 완답이다.
     */
    private SectionAnswer resolveSection(SectionWork work, CallLog calls) {
        Map<String, Judgement> answers = new HashMap<>();
        Set<String> answeredBy = new HashSet<>();
        List<Question> asked = work.asked();
        try {
            for (int start = 0; start < asked.size(); start += fieldBatchSize) {
                if (Thread.currentThread().isInterrupted()) {
                    return SectionAnswer.unavailable(work);
                }
                int end = Math.min(start + fieldBatchSize, asked.size());
                List<Question> batch = List.copyOf(asked.subList(start, end));
                SPLITTER.ask(batch,
                    questions -> {
                        Answers reply = call(work, questions, state(work, work.questions(), false), calls);
                        answeredBy.add(reply.provider());
                        return reply.judgements();
                    },
                    question -> {
                        Answers reply = askReduced(work, question, calls);
                        answeredBy.add(reply.provider());
                        return reply.judgements();
                    },
                    answers);
            }
        }
        catch (AnalysisFailedException exception) {
            log.warn("GENERIC_FIELDS_SECTION_UNAVAILABLE reason={} fields={}",
                exception.getClass().getSimpleName(), work.assignment().size());
            return SectionAnswer.unavailable(work);
        }
        boolean byPrimary = answeredBy.stream().allMatch(model.provider()::equals);
        if (!byPrimary) {
            calls.answeredByFallback();
        }
        boolean complete = byPrimary && answeredAll(asked, answers);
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
        return new SectionAnswer(mappings, complete);
    }

    /** 질문 하나로도 토큰 한도를 넘으면, 그 칸 하나만 담은 축소 state로 한 번만 다시 묻는다. 또 넘으면 답 없이 둔다. */
    private Answers askReduced(SectionWork work, Question question, CallLog calls) {
        log.warn("GENERIC_FIELDS_TOKEN_LIMIT_REDUCED_STATE_RETRY questions=1 stateFields=1");
        List<Question> single = List.of(question);
        try {
            return call(work, single, state(work, single, true), calls);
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
        CallLog calls
    ) {
        Map<String, ChoiceModel.Question> questions = new LinkedHashMap<>();
        batch.forEach(question -> questions.put(question.id(),
            ChoiceModel.Question.of(instructions(question.id()), work.criteria())));
        try {
            Answers answers = model.answer(state, questions);
            calls.succeeded();
            return answers;
        }
        catch (RuntimeException failed) {
            calls.failedOnce();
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

    private SectionWork plan(Section section, Section parent, Set<String> decidedCandidateIds) {
        String category = section.category();
        SectionContext sectionContext = SectionContext.of(section, parent, categories);
        boolean confirmed = sectionContext.confirmed();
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

        Map<String, Object> context = sectionContext.provider();
        boolean extended = sectionContext.extended();
        List<Question> questions = new ArrayList<>();
        Map<String, String> assignment = new LinkedHashMap<>();
        for (FieldCandidate field : section.fields()) {
            assignment.put(field.candidateId(), add(questions, FieldAppearance.observation(field, -1, extended)));
        }
        if (section.items() != null) {
            Map<String, List<String>> askedRows = new HashMap<>();
            for (int row = 0; row < section.items().size(); row++) {
                Item item = section.items().get(row);
                String fingerprint = FieldAppearance.ofRow(item, extended);
                List<String> asked = askedRows.get(fingerprint);
                if (asked != null) {
                    for (int index = 0; index < item.fields().size(); index++) {
                        assignment.put(item.fields().get(index).candidateId(), asked.get(index));
                    }
                    continue;
                }
                List<String> ids = new ArrayList<>();
                for (FieldCandidate field : item.fields()) {
                    String id = add(questions, FieldAppearance.observation(field, row, extended));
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
        List<Question> asked = undecidedQuestions(questions, assignment, decidedCandidateIds);
        return new SectionWork(section.sectionId(), confirmed, Map.copyOf(criteria), context, List.copyOf(questions),
            asked, assignment, Map.copyOf(bindings), candidates, nameGuidance);
    }

    /** 답이 이미 정해진 칸만 가리키는 질문을 뺀 질문. 질문 하나를 여러 칸이 함께 쓰면 한 칸이라도 남아 있을 때 묻는다. */
    private static List<Question> undecidedQuestions(
        List<Question> questions,
        Map<String, String> assignment,
        Set<String> decidedCandidateIds
    ) {
        Set<String> undecided = new HashSet<>();
        assignment.forEach((candidateId, questionId) -> {
            if (!decidedCandidateIds.contains(candidateId)) {
                undecided.add(questionId);
            }
        });
        return questions.stream().filter(question -> undecided.contains(question.id())).toList();
    }

    /** 물은 질문이 있고 그 질문마다 답을 받았는지. */
    private static boolean answeredAll(List<Question> asked, Map<String, Judgement> answers) {
        if (asked.isEmpty()) {
            return false;
        }
        return asked.stream().allMatch(question -> answers.containsKey(question.id()));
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
     * 섹션 병렬 수와 배치 크기만 바꾼다. 시한은 걸지 않는다.
     */
    public ChoiceFieldAnalyzer withBatching(int sectionConcurrency, int fieldBatchSize) {
        return new ChoiceFieldAnalyzer(model, categories, fields, sectionConcurrency, fieldBatchSize,
            TimeBudget.unlimited());
    }

    /**
     * 평가 실행용 공급자 사본. 질문 구성과 배치는 원본과 같고 모델 호출만 {@code model}로 보낸다.
     */
    public ChoiceFieldAnalyzer withModel(ChoiceModel model, int sectionConcurrency, int fieldBatchSize) {
        return new ChoiceFieldAnalyzer(model, categories, fields, sectionConcurrency, fieldBatchSize,
            TimeBudget.unlimited());
    }

    private record Question(String id, Map<String, Object> observation) {
    }

    /**
     * @param questions 섹션의 모든 질문. 공급자에 보내는 칸 관찰값은 여기서 만든다
     * @param asked 그 가운데 실제로 묻는 질문. 이미 답이 정해진 칸만 가리키는 질문은 빠진다
     */
    private record SectionWork(
        String sectionId,
        boolean confirmed,
        Map<String, String> criteria,
        Map<String, Object> context,
        List<Question> questions,
        List<Question> asked,
        Map<String, String> assignment,
        Map<String, Binding> bindings,
        Map<String, FieldCandidate> candidates,
        String nameGuidance
    ) {
    }

    /** 섹션 하나의 답과 그 섹션을 주 공급자가 빠짐없이 답했는지. */
    private record SectionAnswer(Map<String, FieldMapping> mappings, boolean complete) {

        /** 답을 받지 못한 섹션의 모든 칸을 분석 불가로 표시한다. */
        private static SectionAnswer unavailable(SectionWork work) {
            Map<String, FieldMapping> unavailable = new LinkedHashMap<>();
            work.assignment().keySet().forEach(candidateId -> unavailable.put(candidateId,
                new FieldMapping(null, 0.0, work.confirmed(), Reason.LLM_UNAVAILABLE)));
            return new SectionAnswer(unavailable, false);
        }
    }

    /** 요청 하나가 공급자에 보낸 호출의 수와 실패 여부. 섹션 작업자 여럿이 함께 적는다. */
    private static final class CallLog {

        private final AtomicInteger count = new AtomicInteger();
        private final AtomicBoolean failed = new AtomicBoolean();

        private void succeeded() {
            count.incrementAndGet();
        }

        private void failedOnce() {
            count.incrementAndGet();
            failed.set(true);
        }

        /** 대체 모델이 답했다면 주 공급자의 호출이 실패한 것이다. */
        private void answeredByFallback() {
            failed.set(true);
        }

        private int count() {
            return count.get();
        }

        private boolean failed() {
            return failed.get();
        }
    }
}
