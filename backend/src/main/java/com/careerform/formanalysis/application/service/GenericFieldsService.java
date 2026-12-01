package com.careerform.formanalysis.application.service;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.careerform.formanalysis.api.dto.GenericFieldsRequest.SemanticContext;
import com.careerform.formanalysis.application.routing.FormAnalysisRouter;
import com.careerform.formanalysis.infrastructure.llm.ChoiceFieldResolver;
import com.careerform.formanalysis.domain.FieldInteractionPolicy;
import com.careerform.formanalysis.domain.GenericFieldPolicy;
import com.careerform.formanalysis.domain.GenericProfileSemantics;
import com.careerform.formanalysis.application.routing.GenericRouteKind;
import com.careerform.formanalysis.domain.SupportedProfileFields;
import com.careerform.formanalysis.application.port.FieldMappingResolver;
import com.careerform.formanalysis.application.port.FieldMappingResolver.DerivedRecipe;
import com.careerform.formanalysis.api.dto.GenericFieldsRequest;
import com.careerform.formanalysis.api.dto.GenericFieldsRequest.FieldCandidate;
import com.careerform.formanalysis.api.dto.GenericFieldsRequest.FormControl;
import com.careerform.formanalysis.api.dto.GenericFieldsRequest.FormElement;
import com.careerform.formanalysis.api.dto.GenericFieldsRequest.InputType;
import com.careerform.formanalysis.api.dto.GenericFieldsRequest.Item;
import com.careerform.formanalysis.api.dto.GenericFieldsRequest.Section;
import com.careerform.formanalysis.api.dto.GenericFieldsRequest.SemanticSource;
import com.careerform.formanalysis.api.dto.GenericFieldsRequest.Visibility;
import com.careerform.formanalysis.infrastructure.llm.ChoiceFieldResolver.Mapping;
import com.careerform.formanalysis.infrastructure.llm.ChoiceFieldResolver.Resolution;
import com.careerform.formanalysis.domain.GenericFieldPolicy.Assessment;
import com.careerform.formanalysis.api.dto.GenericFieldsResponse;
import com.careerform.formanalysis.api.dto.GenericFieldsResponse.DatePart;
import com.careerform.formanalysis.api.dto.GenericFieldsResponse.DatePartBinding;
import com.careerform.formanalysis.api.dto.GenericFieldsResponse.Diagnostics;
import com.careerform.formanalysis.api.dto.GenericFieldsResponse.Field;
import com.careerform.formanalysis.api.dto.GenericFieldsResponse.Inference;
import com.careerform.formanalysis.api.dto.GenericFieldsResponse.NameBinding;
import com.careerform.formanalysis.api.dto.GenericFieldsResponse.Reason;

@Service
public final class GenericFieldsService {

    private final Optional<ChoiceFieldResolver> resolver;
    private final FormAnalysisRouter router;
    private final GenericFieldPolicy fieldPolicy;
    private final SupportedProfileFields supportedProfileFields;

    public GenericFieldsService(
        Optional<ChoiceFieldResolver> resolver,
        FormAnalysisRouter router,
        FieldInteractionPolicy interactionPolicy,
        SupportedProfileFields supportedProfileFields
    ) {
        this.resolver = resolver;
        this.router = router;
        this.fieldPolicy = new GenericFieldPolicy(interactionPolicy, supportedProfileFields);
        this.supportedProfileFields = supportedProfileFields;
    }

    public GenericFieldsResponse analyze(GenericFieldsRequest request) {
        validate(request);
        GenericRouteKind route = router.routeGeneric(request.site().host(), request.site().pathPattern());
        if (route == GenericRouteKind.STATIC_POLICY_PRESENT) {
            return GenericFieldsResponse.staticPolicyPresent(request.snapshotId());
        }
        if (route == GenericRouteKind.POLICY_UNAVAILABLE) {
            return GenericFieldsResponse.policyUnavailable(request.snapshotId());
        }
        long startedAt = System.nanoTime();
        Map<String, Mapping> mappings = new HashMap<>();
        for (Section section : request.sections()) {
            List<FieldCandidate> candidates = new ArrayList<>(section.fields());
            if (section.items() != null) {
                section.items().forEach(item -> candidates.addAll(item.fields()));
            }
            for (FieldCandidate candidate : candidates) {
                String key = GenericProfileSemantics.certificateDateKey(section.category(), candidate);
                if (key != null) {
                    mappings.put(candidate.candidateId(), new Mapping(key, 1.0, true, null));
                }
            }
        }
        int jevCalls = 0;
        if (resolver.isPresent()) {
            Resolution resolution = resolver.get().resolve(request);
            resolution.mappings().forEach(mappings::putIfAbsent);
            jevCalls = resolution.modelCalls();
        }
        for (Section section : request.sections()) {
            List<FieldCandidate> candidates = new ArrayList<>(section.fields());
            if (section.items() != null) {
                section.items().forEach(item -> candidates.addAll(item.fields()));
            }
            for (FieldCandidate candidate : candidates) {
                String key = GenericProfileSemantics.choiceKey(section.displayName(), candidate);
                if (key != null && supportedProfileFields.contains(key)) {
                    mappings.put(candidate.candidateId(), new Mapping(key, 1.0, true, null));
                }
            }
            for (FieldCandidate candidate : candidates) {
                String military = GenericProfileSemantics.militaryKey(section.category(), section.displayName(),
                    candidate);
                Mapping current = mappings.get(candidate.candidateId());
                // 합성 선택지는 병역 상태를 직접 밝힌다. 모델이 다른 병역 키를 준 경우도 바로잡는다.
                if (military != null && supportedProfileFields.contains(military) && (current == null
                    || current.binding() == null && current.reason() == null && (current.profileFieldKey() == null
                        || current.profileFieldKey().startsWith("military.")))) {
                    mappings.put(candidate.candidateId(),
                        new Mapping(military, 1.0, current == null || current.categoryConfirmed(), null));
                }
            }
            for (FieldCandidate candidate : candidates) {
                String key = GenericProfileSemantics.englishNameKey(section.category(), candidate);
                Mapping current = mappings.get(candidate.candidateId());
                // 명시된 단일 성·이름 라벨은 전체 영문 이름 조합 판정보다 구체적이다.
                if (key != null && supportedProfileFields.contains(key) && (current == null
                    || current.profileFieldKey() == null && current.reason() == null
                        && (current.binding() == null || current.binding() instanceof NameBinding name
                            && name.recipe().name().startsWith("ENGLISH_FULL_NAME")))) {
                    mappings.put(candidate.candidateId(),
                        new Mapping(key, 1.0, current == null || current.categoryConfirmed(), null));
                }
            }
        }
        for (Section section : request.sections()) {
            List<FieldCandidate> candidates = new ArrayList<>(section.fields());
            if (section.items() != null) {
                section.items().forEach(item -> candidates.addAll(item.fields()));
            }
            for (FieldCandidate candidate : candidates) {
                Mapping current = mappings.get(candidate.candidateId());
                if (current != null && (current.binding() != null || current.reason() != null)) {
                    continue;
                }
                String key = GenericProfileSemantics.certificateNumberKey(section.category(), candidate,
                    current == null ? null : current.profileFieldKey());
                if (key != null && supportedProfileFields.contains(key)) {
                    mappings.put(candidate.candidateId(),
                        new Mapping(key, 1.0, current == null || current.categoryConfirmed(), null));
                }
            }
        }
        for (Section section : request.sections()) {
            List<FieldCandidate> candidates = new ArrayList<>(section.fields());
            if (section.items() != null) {
                section.items().forEach(item -> candidates.addAll(item.fields()));
            }
            applyPersonalAndSensitiveRules(section, candidates, mappings);
            applyAdmissionKindRule(section, candidates, mappings);
            // 예/아니오 상태 키는 긍정·부정 두 의미만 가진 선택칸에만 둔다. 종류를 고르는 칸에 붙은 상태 키는 기권한다.
            for (FieldCandidate candidate : candidates) {
                Mapping current = mappings.get(candidate.candidateId());
                if (current != null && current.binding() == null
                    && GenericProfileSemantics.isYesNoStatusKey(current.profileFieldKey())
                    && !(current.profileFieldKey().endsWith(".transferStatus")
                        && GenericProfileSemantics.isAdmissionKindChoice(candidate))
                    && GenericProfileSemantics.meaningfulChoiceOptions(candidate) != null
                    && !GenericProfileSemantics.isPositiveNegativeChoice(candidate)) {
                    mappings.put(candidate.candidateId(),
                        new Mapping(null, current.confidence(), current.categoryConfirmed(), null));
                }
            }
        }
        // 이름은 한 줄 입력칸에만 쓴다. 자기소개서 같은 여러 줄 칸에 이름을 넣지 않는다.
        for (FieldCandidate candidate : request.fieldCandidatesInTraversalOrder()) {
            Mapping mapping = mappings.get(candidate.candidateId());
            if (mapping != null && candidate.element() == FormElement.TEXTAREA
                && (mapping.binding() instanceof NameBinding || mapping.profileFieldKey() != null
                    && NAME_KEYS.contains(mapping.profileFieldKey()))) {
                mappings.put(candidate.candidateId(),
                    new Mapping(null, mapping.confidence(), mapping.categoryConfirmed(), null));
            }
        }
        Set<String> inferred = new HashSet<>();
        Map<String, Inference> resultTargets = new HashMap<>();
        for (Section section : request.sections()) {
            inferPairedDates(section.fields(), mappings, inferred);
            markLanguageResultTargets(section.fields(), mappings, resultTargets);
            if (section.items() != null) {
                section.items().forEach(item -> {
                    inferPairedDates(item.fields(), mappings, inferred);
                    markLanguageResultTargets(item.fields(), mappings, resultTargets);
                });
            }
        }
        List<Field> fields = new ArrayList<>();
        for (FieldCandidate candidate : request.fieldCandidatesInTraversalOrder()) {
            Mapping mapping = mappings.get(candidate.candidateId());
            if (mapping == null) {
                mapping = new Mapping(null, 0.0, false, Reason.LLM_UNAVAILABLE);
            }
            Assessment assessment =
                fieldPolicy.assess(candidate, mapping.profileFieldKey(), mapping.binding(),
                    request.supportedWriteCommands());
            fields.add(new Field(candidate.candidateId(), mapping.profileFieldKey(), mapping.confidence(),
                mapping.categoryConfirmed(), mapping.reason(), assessment.autofillPolicy(),
                assessment.interactionStatus(), assessment.writePlan(), mapping.binding(),
                inferred.contains(candidate.candidateId()) ? Inference.PAIRED_DATE
                    : resultTargets.get(candidate.candidateId())));
        }
        long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
        return GenericFieldsResponse.complete(request.snapshotId(), fields, new Diagnostics(jevCalls, elapsedMs));
    }

    /** 이름 한 칸·생년월일 선택칸·보훈장애 상세칸을 칸 자신의 라벨과 구조로 정한다. 모델이 정한 다른 범주 키는 덮어쓰지 않는다. */
    private void applyPersonalAndSensitiveRules(
        Section section,
        List<FieldCandidate> candidates,
        Map<String, Mapping> mappings
    ) {
        if ("PERSONAL".equals(section.category())) {
            List<FieldCandidate> names = candidates.stream()
                .filter(GenericProfileSemantics::isSingleKoreanNameLabel).toList();
            boolean separateParts = candidates.stream().anyMatch(GenericProfileSemantics::isFamilyNameLabel)
                // 이름 칸 자신의 모델 답은 다른 칸이 따로 있다는 근거가 아니다.
                || candidates.stream().filter(field -> !names.contains(field))
                    .map(field -> mappings.get(field.candidateId())).filter(Objects::nonNull)
                    .map(Mapping::profileFieldKey).anyMatch(key -> "personal.personal.koreanFamilyName".equals(key)
                        || "personal.personal.koreanGivenName".equals(key));
            if (names.size() == 1 && !separateParts && nameRuleApplies(mappings.get(names.getFirst().candidateId()))) {
                Mapping current = mappings.get(names.getFirst().candidateId());
                mappings.put(names.getFirst().candidateId(), new Mapping(null, 1.0,
                    current == null || current.categoryConfirmed(), null,
                    NameBinding.from(
                        DerivedRecipe.KOREAN_FULL_NAME)));
            }
            Map<DatePart, FieldCandidate> parts = new LinkedHashMap<>();
            boolean ambiguous = false;
            for (FieldCandidate field : candidates) {
                if (!GenericProfileSemantics.isBirthDateLabel(field) || !abstained(mappings.get(field.candidateId()))) {
                    continue;
                }
                DatePart part = GenericProfileSemantics.datePartOf(field);
                if (part == null) {
                    continue;
                }
                ambiguous |= parts.putIfAbsent(part, field) != null;
            }
            if (!ambiguous && parts.size() >= 2 && supportedProfileFields.contains(BIRTH_DATE)) {
                parts.forEach((part, field) -> {
                    Mapping current = mappings.get(field.candidateId());
                    mappings.put(field.candidateId(), new Mapping(BIRTH_DATE, 1.0,
                        current == null || current.categoryConfirmed(), null,
                        DatePartBinding.from(part)));
                });
            }
        }
        boolean veteranSection = candidates.stream().map(field -> mappings.get(field.candidateId()))
            .filter(Objects::nonNull).map(Mapping::profileFieldKey)
            .anyMatch(key -> key != null && key.startsWith("veteran."));
        for (FieldCandidate field : candidates) {
            Mapping current = mappings.get(field.candidateId());
            String currentKey = current == null ? null : current.profileFieldKey();
            String detail = GenericProfileSemantics.disabilityDetailKey(field);
            String family = "disability.";
            if (detail == null) {
                detail = GenericProfileSemantics.veteranDetailKey(field);
                family = "veteran.";
            }
            if (detail == null && veteranSection && GenericProfileSemantics.isRelationLabel(field)) {
                detail = "veteran.veteran.veteranRelation";
                family = "veteran.";
            }
            if (detail == null || !supportedProfileFields.contains(detail)
                || !(abstained(current) || currentKey != null && currentKey.startsWith(family)
                    && (current.binding() == null && current.reason() == null))) {
                continue;
            }
            mappings.put(field.candidateId(), new Mapping(detail, 1.0, current == null || current.categoryConfirmed(), null));
        }
        applyStructuralStatus(candidates, mappings, "veteran.", "veteran.veteran.veteranStatus", "장애");
        applyStructuralStatus(candidates, mappings, "disability.", "disability.disability.disabilityStatus", "보훈");
    }

    /**
     * 같은 섹션에 보훈·장애 상세 키가 신뢰도 1.0으로 정해졌고 상태 키는 없을 때, 기권한 긍정·부정 두 의미 선택칸이
     * 정확히 하나면 그 칸을 상태 칸으로 본다. 다른 항목을 가리키는 라벨과 동의·증빙 질문은 제외한다.
     */
    private void applyStructuralStatus(
        List<FieldCandidate> candidates,
        Map<String, Mapping> mappings,
        String family,
        String statusKey,
        String otherTopic
    ) {
        if (!supportedProfileFields.contains(statusKey)) {
            return;
        }
        boolean confirmedDetail = false;
        for (FieldCandidate field : candidates) {
            Mapping mapping = mappings.get(field.candidateId());
            String key = mapping == null ? null : mapping.profileFieldKey();
            if (statusKey.equals(key)) {
                return;
            }
            confirmedDetail |= key != null && key.startsWith(family) && mapping.confidence() >= 1.0;
        }
        if (!confirmedDetail) {
            return;
        }
        List<FieldCandidate> statuses = candidates.stream()
            .filter(field -> abstained(mappings.get(field.candidateId())))
            .filter(GenericProfileSemantics::isPositiveNegativeChoice)
            .filter(field -> !GenericProfileSemantics.isConsentLabel(field))
            .filter(field -> GenericProfileSemantics.ownLabels(field).stream().noneMatch(label -> label.contains(otherTopic)))
            .toList();
        if (statuses.size() != 1) {
            return;
        }
        Mapping current = mappings.get(statuses.getFirst().candidateId());
        mappings.put(statuses.getFirst().candidateId(),
            new Mapping(statusKey, 1.0, current == null || current.categoryConfirmed(), null));
    }

    private static final String BIRTH_DATE = "personal.personal.birthDate";

    private static final String LANGUAGE_RESULT = "languages.languageTest.grade";
    private static final Pattern SCORE_LABEL =
        Pattern.compile("(?:시험|취득)?점수|score", Pattern.CASE_INSENSITIVE);
    private static final Pattern GRADE_LABEL =
        Pattern.compile("등급|급수|레벨|grade|level", Pattern.CASE_INSENSITIVE);

    /**
     * 한 어학 기록 안에 기권한 점수 입력칸과 등급 선택칸이 하나씩 있으면 둘 다 후보로 표시한다.
     * 어느 칸이 맞는지는 값 모양에 달려 있어 서버는 고르지 않는다(LANGUAGE_RESULT_CRITERION).
     */
    private void markLanguageResultTargets(
        List<FieldCandidate> fields,
        Map<String, Mapping> mappings,
        Map<String, Inference> targets
    ) {
        boolean languageRecord = false;
        List<String> resultMapped = new ArrayList<>();
        for (FieldCandidate field : fields) {
            Mapping mapping = mappings.get(field.candidateId());
            String key = mapping == null ? null : mapping.profileFieldKey();
            if (LANGUAGE_RESULT.equals(key)) {
                resultMapped.add(field.candidateId());
            }
            languageRecord |= key != null && key.startsWith("languages.languageTest.");
        }
        if (!languageRecord) {
            return;
        }
        List<FieldCandidate> scores = resultCandidates(fields, mappings, FormElement.INPUT,
            SCORE_LABEL);
        List<FieldCandidate> grades = resultCandidates(fields, mappings, FormElement.SELECT,
            GRADE_LABEL);
        if (scores.size() != 1 || grades.size() != 1) {
            return;
        }
        FieldCandidate score = scores.getFirst();
        FieldCandidate grade = grades.getFirst();
        // 모델이 한 칸만 골랐으면 그 판정을 따른다. 둘 다 기권했거나 둘 다 같은 키를 받은 경우만 후보로 남긴다.
        boolean bothAbstained = resultMapped.isEmpty();
        boolean bothDuplicated = resultMapped.size() == 2 && resultMapped.contains(score.candidateId())
            && resultMapped.contains(grade.candidateId());
        if (!bothAbstained && !bothDuplicated) {
            return;
        }
        for (FieldCandidate field : List.of(score, grade)) {
            Mapping current = mappings.get(field.candidateId());
            mappings.put(field.candidateId(), new Mapping(LANGUAGE_RESULT,
                current == null || current.profileFieldKey() == null ? 0.9 : current.confidence(),
                current == null || current.categoryConfirmed(), null));
        }
        targets.put(score.candidateId(), Inference.LANGUAGE_SCORE);
        targets.put(grade.candidateId(), Inference.LANGUAGE_GRADE);
    }

    private static List<FieldCandidate> resultCandidates(
        List<FieldCandidate> fields,
        Map<String, Mapping> mappings,
        FormElement element,
        Pattern label
    ) {
        return fields.stream().filter(field -> {
            Mapping mapping = mappings.get(field.candidateId());
            String name = field.displayName() == null ? "" : Normalizer.normalize(field.displayName(),
                Normalizer.Form.NFKC).replaceAll("[\\s()\\[\\]*:]+", "");
            boolean open = mapping == null || mapping.binding() == null && mapping.reason() == null
                && (mapping.profileFieldKey() == null || LANGUAGE_RESULT.equals(mapping.profileFieldKey()));
            return field.visibility() == Visibility.VISIBLE && field.element() == element
                && open && label.matcher(name).matches();
        }).toList();
    }

    private void inferPairedDates(List<FieldCandidate> fields, Map<String, Mapping> mappings, Set<String> inferred) {
        Map<String, List<FieldCandidate>> containers = new LinkedHashMap<>();
        for (FieldCandidate field : fields) {
            if (field.containerId() != null) {
                containers.computeIfAbsent(field.containerId(), ignored -> new ArrayList<>()).add(field);
            }
        }
        for (List<FieldCandidate> pair : containers.values()) {
            if (pair.size() != 2 || pair.stream().anyMatch(field ->
                field.visibility() != Visibility.VISIBLE
                    || !hasDateEvidence(field)
                    || field.element() != FormElement.INPUT
                    || field.control() != FormControl.TEXT)) {
                continue;
            }
            FieldCandidate start = pair.getFirst();
            FieldCandidate end = pair.getLast();
            Mapping startMapping = mappings.get(start.candidateId());
            Mapping endMapping = mappings.get(end.candidateId());
            if (sameRow(start, end) && abstained(startMapping) && abstained(endMapping)) {
                inferRowDates(fields, pair, mappings, inferred);
                continue;
            }
            if (!sameRow(start, end) || startMapping == null || startMapping.profileFieldKey() != null
                || startMapping.binding() != null || startMapping.reason() != null
                || endMapping == null || endMapping.profileFieldKey() == null
                || endMapping.binding() != null || endMapping.reason() != null
                || !endMapping.profileFieldKey().endsWith(".endDate")) {
                continue;
            }
            String endKey = endMapping.profileFieldKey();
            String startKey = endKey.substring(0, endKey.length() - "endDate".length()) + "startDate";
            if (!supportedProfileFields.contains(startKey) || fields.stream().anyMatch(field ->
                sameRow(start, field) && mappings.containsKey(field.candidateId())
                    && startKey.equals(mappings.get(field.candidateId()).profileFieldKey()))) {
                continue;
            }
            mappings.put(start.candidateId(),
                new Mapping(startKey, endMapping.confidence(), endMapping.categoryConfirmed(), null));
            inferred.add(start.candidateId());
        }
    }

    private static final Set<String> NAME_KEYS = Set.of("personal.personal.koreanFamilyName",
        "personal.personal.koreanGivenName", "personal.personal.englishFamilyName",
        "personal.personal.englishGivenName");

    private static final Pattern DATE_EVIDENCE = Pattern.compile(
        "(년\\s*월|연\\s*월|년월일|일자|날짜|기간|\\bdate\\b|y{2,4}[-./ ]?mm|\\bmm\\b|\\bdd\\b)",
        Pattern.CASE_INSENSITIVE);

    /** 칸 자신의 입력 형식이나 라벨이 날짜를 가리킬 때만 날짜 쌍으로 본다. */
    private static boolean hasDateEvidence(FieldCandidate field) {
        SemanticContext context = field.semanticContext();
        if (context != null && context.inputType() == InputType.DATE) {
            return true;
        }
        List<String> texts = new ArrayList<>();
        texts.add(field.displayName());
        texts.add(field.placeholder());
        if (context != null && context.labels() != null) {
            context.labels().stream()
                .filter(label -> label.source() != SemanticSource.SECTION_HEADING)
                .forEach(label -> texts.add(label.text()));
        }
        return texts.stream().anyMatch(text -> text != null && DATE_EVIDENCE.matcher(text).find());
    }

    /** 입학·편입 두 선택지만 가진 입학구분 칸은 같은 항목(없으면 같은 섹션)의 학력 기록으로 편입유무·입학유형 키를 정한다. */
    private void applyAdmissionKindRule(
        Section section,
        List<FieldCandidate> candidates,
        Map<String, Mapping> mappings
    ) {
        if (!"EDUCATION".equals(section.category())) {
            return;
        }
        for (FieldCandidate candidate : candidates) {
            Mapping current = mappings.get(candidate.candidateId());
            if (current == null || !GenericProfileSemantics.isAdmissionKindChoice(candidate)
                || !(abstained(current) || isAdmissionKey(current.profileFieldKey()))) {
                continue;
            }
            List<FieldCandidate> siblings = candidates;
            if (section.items() != null) {
                for (Item item : section.items()) {
                    if (item.fields().contains(candidate)) {
                        siblings = item.fields();
                    }
                }
            }
            String key = admissionKey(candidate, siblings, mappings);
            if (key == null && siblings != candidates) {
                key = admissionKey(candidate, candidates, mappings);
            }
            if (key != null && supportedProfileFields.contains(key)) {
                mappings.put(candidate.candidateId(), new Mapping(key, 1.0, current.categoryConfirmed(), null));
            }
        }
    }

    private static boolean isAdmissionKey(String key) {
        return key != null && key.startsWith("education.")
            && (key.endsWith(".transferStatus") || key.endsWith(".admissionType"));
    }

    /** 형제 칸의 키가 대학교 기록만 가리키면 편입유무, 대학원 기록만 가리키면 입학유형이다. 둘 다이거나 없으면 null이다. */
    private static String admissionKey(
        FieldCandidate candidate,
        List<FieldCandidate> siblings,
        Map<String, Mapping> mappings
    ) {
        boolean university = false;
        boolean graduate = false;
        for (FieldCandidate sibling : siblings) {
            Mapping mapping = mappings.get(sibling.candidateId());
            String key = sibling == candidate || mapping == null ? null : mapping.profileFieldKey();
            university |= key != null && key.startsWith("education.university.");
            graduate |= key != null && key.startsWith("education.graduateSchool.");
        }
        if (university == graduate) {
            return null;
        }
        return university ? "education.university.transferStatus" : "education.graduateSchool.admissionType";
    }

    /** 모델 판단이 자동 기입 기준보다 낮으면 칸 구조로 정한 규칙이 대신 정한다. */
    private static final double MODEL_SURE_CONFIDENCE = 0.8;

    /**
     * 이름 한 칸 규칙은 모델이 기권했거나, 같은 전체 이름을 골랐거나, 자동 기입 기준보다 낮게 답했을 때 적용한다.
     * 모델이 다른 답을 기준 이상으로 고른 칸은 그대로 둔다.
     */
    private static boolean nameRuleApplies(Mapping mapping) {
        if (mapping == null || abstained(mapping)) {
            return true;
        }
        if (mapping.reason() != null) {
            return false;
        }
        boolean sameAnswer = mapping.binding() instanceof NameBinding name
            && name.recipe() == DerivedRecipe.KOREAN_FULL_NAME;
        return sameAnswer || mapping.confidence() < MODEL_SURE_CONFIDENCE;
    }

    private static boolean abstained(Mapping mapping) {
        return mapping != null && mapping.profileFieldKey() == null && mapping.binding() == null
            && mapping.reason() == null;
    }

    /** 두 날짜가 모두 기권하면 같은 행의 다른 매핑이 한 항목 묶음으로만 모일 때 그 묶음의 기간으로 본다. */
    private void inferRowDates(
        List<FieldCandidate> fields,
        List<FieldCandidate> pair,
        Map<String, Mapping> mappings,
        Set<String> inferred
    ) {
        FieldCandidate start = pair.getFirst();
        Set<String> prefixes = new HashSet<>();
        int siblings = 0;
        double confidence = 1.0;
        boolean confirmed = true;
        for (FieldCandidate field : fields) {
            Mapping mapping = mappings.get(field.candidateId());
            if (pair.contains(field) || !sameRow(start, field) || mapping == null
                || mapping.profileFieldKey() == null) {
                continue;
            }
            String key = mapping.profileFieldKey();
            prefixes.add(key.substring(0, key.lastIndexOf('.') + 1));
            if (key.endsWith(".startDate") || key.endsWith(".endDate")) {
                return;
            }
            siblings++;
            confidence = Math.min(confidence, mapping.confidence());
            confirmed &= mapping.categoryConfirmed();
        }
        if (siblings < 2 || prefixes.size() != 1) {
            return;
        }
        String prefix = prefixes.iterator().next();
        if (!supportedProfileFields.contains(prefix + "startDate")
            || !supportedProfileFields.contains(prefix + "endDate")) {
            return;
        }
        mappings.put(start.candidateId(), new Mapping(prefix + "startDate", confidence, confirmed, null));
        mappings.put(pair.getLast().candidateId(), new Mapping(prefix + "endDate", confidence, confirmed, null));
        inferred.add(start.candidateId());
        inferred.add(pair.getLast().candidateId());
    }

    private static boolean sameRow(FieldCandidate first, FieldCandidate second) {
        return Objects.equals(first.semanticContext() == null ? null : first.semanticContext().repeat(),
            second.semanticContext() == null ? null : second.semanticContext().repeat());
    }

    private static void validate(GenericFieldsRequest request) {
        Set<String> sectionIds = new HashSet<>();
        for (Section section : request.sections()) {
            if (!sectionIds.add(section.sectionId())) {
                invalid();
            }
        }
        for (Section section : request.sections()) {
            String parent = section.parentSectionId();
            if (parent != null && (parent.equals(section.sectionId()) || !sectionIds.contains(parent))) {
                invalid();
            }
        }
        Set<String> candidateIds = new HashSet<>();
        for (FieldCandidate candidate : request.fieldCandidatesInTraversalOrder()) {
            if (!candidateIds.add(candidate.candidateId())) {
                invalid();
            }
        }
    }

    private static void invalid() {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "범용 칸 구조 요청을 처리할 수 없습니다");
    }
}
