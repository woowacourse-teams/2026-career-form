package com.careerform.formanalysis.policy.domain;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;

import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest;
import com.careerform.formanalysis.common.domain.binding.DirectBinding;
import com.careerform.formanalysis.common.domain.binding.ValueBinding;

public final class CompanyFormPolicy {

    private static final HplaceFormFingerprint HPLACE_FINGERPRINT = new HplaceFormFingerprint();
    private static final GreetingFormFingerprint GREETING_FINGERPRINT = new GreetingFormFingerprint();
    private static final LotteFormFingerprint LOTTE_FINGERPRINT = new LotteFormFingerprint();
    private static final CareerlinkFormFingerprint CAREERLINK_FINGERPRINT = new CareerlinkFormFingerprint();
    private static final SamsungFormFingerprint SAMSUNG_FINGERPRINT = new SamsungFormFingerprint();
    private static final Set<String> NO_ACTION_COMPANIES = Set.of("greeting", "hplace", "careerlink", "samsung");

    private final List<SectionContract> sectionContracts;
    private final ExecutionPolicy executionPolicy;
    private final String companyKey;
    private final long version;
    private final PreparationFingerprint preparationFingerprint;
    private final FieldsFingerprint fieldsFingerprint;
    private final List<ActionRule> actionRules;
    private final List<FieldRule> fieldRules;
    // 불변 executionPolicy에서 파생되는 staged address 노드의 지연 캐시(요청마다 재직렬화 방지)
    private volatile JsonNode stagedAddress;

    private CompanyFormPolicy(
        String companyKey,
        long version,
        PreparationFingerprint preparationFingerprint,
        FieldsFingerprint fieldsFingerprint,
        List<ActionRule> actionRules,
        List<FieldRule> fieldRules,
        List<SectionContract> sectionContracts,
        ExecutionPolicy executionPolicy
    ) {
        this.sectionContracts = List.copyOf(sectionContracts);
        this.executionPolicy = executionPolicy;
        this.companyKey = companyKey;
        this.version = version;
        this.preparationFingerprint = preparationFingerprint;
        this.fieldsFingerprint = fieldsFingerprint;
        this.actionRules = List.copyOf(actionRules);
        this.fieldRules = List.copyOf(fieldRules);
    }

    public static CompanyFormPolicy create(
        String companyKey,
        long version,
        PreparationFingerprint preparationFingerprint,
        FieldsFingerprint fieldsFingerprint,
        List<ActionRule> actionRules,
        List<FieldRule> fieldRules,
        Predicate<String> isSupportedProfileKey
    ) {
        return create(companyKey, version, preparationFingerprint, fieldsFingerprint, actionRules, fieldRules,
            List.of(), null, isSupportedProfileKey);
    }

    public static CompanyFormPolicy create(
        String companyKey,
        long version,
        PreparationFingerprint preparationFingerprint,
        FieldsFingerprint fieldsFingerprint,
        List<ActionRule> actionRules,
        List<FieldRule> fieldRules,
        List<SectionContract> sectionContracts,
        ExecutionPolicy executionPolicy,
        Predicate<String> isSupportedProfileKey
    ) {
        if (sectionContracts == null || sectionContracts.size() > 16
            || sectionContracts.stream().map(SectionContract::sectionId).distinct().count() != sectionContracts.size()) invalidPolicy();
        requireText(companyKey);
        if (version < 1
            || preparationFingerprint == null
            || fieldsFingerprint == null
            || actionRules == null
            || fieldRules == null
            || isSupportedProfileKey == null) {
            invalidPolicy();
        }
        if (preparationFingerprint.noActionPreparation() && !NO_ACTION_COMPANIES.contains(companyKey)) {
            invalidPolicy();
        }
        if (fieldsFingerprint.anySection() && !"greeting".equals(companyKey)) {
            invalidPolicy();
        }
        if (preparationFingerprint.noActionPreparation() && !actionRules.isEmpty() && sectionContracts.isEmpty()) {
            invalidPolicy();
        }
        requireUniqueActionRules(actionRules);
        requireUniqueFieldRules(fieldRules);
        // address 노드는 SEARCH_ADDRESS 규칙이 있을 때만 한 번 계산한다.
        String addressActionId = sectionContracts.isEmpty() || actionRules.stream()
            .noneMatch(r -> r.kind()==ActionKind.SEARCH_ADDRESS && r.structuralNames().size()==1) ? null
            : StagedAddressContract.address(executionPolicy).path("actionId").asText();
        for (ActionRule rule : actionRules) {
            validateActionRule(rule, preparationFingerprint.requiredSectionIds(), isSupportedProfileKey);
            if (!sectionContracts.isEmpty()) {
                boolean address = rule.kind()==ActionKind.SEARCH_ADDRESS && rule.structuralNames().size()==1
                    && addressActionId.equals(rule.structuralName());
                if (!address && (rule.kind()!=ActionKind.ADD || sectionContracts.stream().flatMap(c->c.actions().stream())
                    .noneMatch(a->a.structuralNames().contains(rule.structuralName())))) invalidPolicy();
            }
        }
        for (FieldRule rule : fieldRules) {
            if (rule == null || !isSupportedBinding(rule.valueBinding(), isSupportedProfileKey)) {
                invalidPolicy();
            }
        }
        List<SectionContract> validatedContracts =
            NativePolicyContract.validate(sectionContracts, fieldRules, executionPolicy);
        return new CompanyFormPolicy(
            companyKey,
            version,
            preparationFingerprint,
            fieldsFingerprint,
            actionRules,
            fieldRules, validatedContracts, executionPolicy
        );
    }

    public List<SectionContract> sectionContracts() { return sectionContracts; }

    public ExecutionPolicy executionPolicy() { return executionPolicy; }

    public JsonNode stagedAddress() {
        JsonNode address = stagedAddress;
        if (address == null) stagedAddress = address = StagedAddressContract.address(executionPolicy);
        return address;
    }

    public String companyKey() {
        return companyKey;
    }

    public boolean greeting() {
        return "greeting".equals(companyKey);
    }

    public boolean hplace() {
        return "hplace".equals(companyKey);
    }

    private boolean lotte() {
        return "lotte".equals(companyKey);
    }

    private boolean careerlink() {
        return "careerlink".equals(companyKey);
    }

    private boolean samsung() {
        return "samsung".equals(companyKey);
    }

    /**
     * 화면 구조가 맞지 않을 때 차단하지 않고 범용 분석으로 보낸다. 커리어링크와 삼성은 이 정책보다 먼저 나온
     * 확장이 같은 주소에서 범용 구조를 보내므로, 그 요청의 결과를 그대로 둔다.
     */
    public boolean fallsBackToGeneric() {
        return careerlink() || samsung();
    }

    /**
     * 라우팅할 때 바로 담는 실행 정책. Hplace 상세 입력 경로에만 있고 나머지는 null이며,
     * 그 경우 FieldsAnalysisService가 ExecutionPolicySource로 채운다.
     */
    public ExecutionPolicy executionPolicyFor(String pathPattern) {
        if (hplace() && HplaceApplicantSite.DETAIL_PATH.equals(pathPattern)) {
            return executionPolicy;
        }
        return null;
    }

    /** 준비 분석 요청의 화면 구조가 이 정책의 지문과 맞는지 본다. 그리팅도 저장 정책 지문을 쓴다. */
    public boolean matches(PreparationAnalysisRequest request) {
        if (hplace()) {
            return HPLACE_FINGERPRINT.matches(this, request);
        }
        if (lotte()) {
            return LOTTE_FINGERPRINT.matches(this, request);
        }
        if (careerlink()) {
            return CAREERLINK_FINGERPRINT.matches(request);
        }
        if (samsung()) {
            return SAMSUNG_FINGERPRINT.matches(request);
        }
        return preparationFingerprint.matches(request);
    }

    /** 필드 분석 요청의 화면 구조가 이 정책의 지문과 맞는지 본다. */
    public boolean matches(FieldsAnalysisRequest request) {
        if (hplace()) {
            return HPLACE_FINGERPRINT.matches(this, request);
        }
        if (greeting()) {
            return GREETING_FINGERPRINT.matches(request);
        }
        if (lotte()) {
            return LOTTE_FINGERPRINT.matches(this, request);
        }
        if (careerlink()) {
            return CAREERLINK_FINGERPRINT.matches(request);
        }
        if (samsung()) {
            return SAMSUNG_FINGERPRINT.matches(request);
        }
        return fieldsFingerprint.matches(request);
    }

    public long version() {
        return version;
    }

    public PreparationFingerprint preparationFingerprint() {
        return preparationFingerprint;
    }

    public FieldsFingerprint fieldsFingerprint() {
        return fieldsFingerprint;
    }

    public List<ActionRule> actionRules() {
        return actionRules;
    }

    public List<FieldRule> fieldRules() {
        return fieldRules;
    }

    private static void requireUniqueActionRules(List<ActionRule> rules) {
        Set<String> structuralNames = new HashSet<>();
        for (ActionRule rule : rules) {
            if (rule == null || !structuralNames.add(rule.structuralName())) {
                invalidPolicy();
            }
        }
    }

    private static void requireUniqueFieldRules(List<FieldRule> rules) {
        Set<FieldRuleIdentity> identities = new HashSet<>();
        for (FieldRule rule : rules) {
            if (rule == null || !identities.add(new FieldRuleIdentity(
                rule.structuralName(),
                rule.requiredDomName(),
                rule.requiredItemGroupId()
            ))) {
                invalidPolicy();
            }
        }
    }

    private record FieldRuleIdentity(
        String structuralName,
        String requiredDomName,
        String requiredItemGroupId
    ) {
    }

    private static void validateActionRule(
        ActionRule rule,
        Set<String> requiredSectionIds,
        Predicate<String> isSupportedProfileKey
    ) {
        if (rule.kind() == ActionKind.REVEAL
            && (isBlank(rule.targetSectionId())
                || !requiredSectionIds.contains(rule.targetSectionId()))) {
            invalidPolicy();
        }
        if (rule.kind() == ActionKind.ADD && rule.targetSectionId() != null) {
            invalidPolicy();
        }
        if ((rule.kind() == ActionKind.SELECT_OPTION || rule.kind() == ActionKind.CHOOSE_RADIO)
            && (isBlank(rule.profileFieldKey()) || !isSupportedProfileKey.test(rule.profileFieldKey())
                || isBlank(rule.targetSectionId()))) {
            invalidPolicy();
        }
    }

    private static void requireText(String value) {
        if (isBlank(value)) {
            invalidPolicy();
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static boolean isSupportedBinding(
        ValueBinding binding,
        Predicate<String> isSupportedProfileKey
    ) {
        return binding != null && binding.usesSupportedKey(isSupportedProfileKey);
    }

    private static void invalidPolicy() {
        throw new IllegalArgumentException("회사 지원서 정책 계약이 올바르지 않습니다");
    }

    public record PreparationFingerprint(
        Set<String> requiredSectionIds,
        List<ActionStructure> requiredActions,
        List<ActionStructure> optionalActions,
        @JsonInclude(JsonInclude.Include.NON_DEFAULT) boolean noActionPreparation
    ) {

        public PreparationFingerprint {
            if (requiredSectionIds == null
                || (!noActionPreparation && requiredSectionIds.isEmpty())
                || requiredActions == null
                || (!noActionPreparation && requiredActions.isEmpty())
                || optionalActions == null
                || (noActionPreparation && (!requiredSectionIds.isEmpty()
                    || !requiredActions.isEmpty() || !optionalActions.isEmpty()))
                || requiredSectionIds.stream().anyMatch(CompanyFormPolicy::isBlank)
                || requiredActions.stream().anyMatch(Objects::isNull)
                || optionalActions.stream().anyMatch(Objects::isNull)) {
                invalidPolicy();
            }
            requiredSectionIds = Set.copyOf(requiredSectionIds);
            requiredActions = List.copyOf(requiredActions);
            optionalActions = List.copyOf(optionalActions);
            Set<String> structuralNames = new HashSet<>();
            if (Stream.concat(requiredActions.stream(), optionalActions.stream())
                .flatMap(structure -> structure.structuralNames().stream())
                .anyMatch(name -> !structuralNames.add(name))) {
                invalidPolicy();
            }
        }

        public PreparationFingerprint(
            Set<String> requiredSectionIds,
            List<ActionStructure> requiredActions,
            List<ActionStructure> optionalActions
        ) {
            this(requiredSectionIds, requiredActions, optionalActions, false);
        }

        public static PreparationFingerprint noActions() {
            return new PreparationFingerprint(Set.of(), List.of(), List.of(), true);
        }

        public PreparationFingerprint(
            Set<String> requiredSectionIds,
            List<ActionStructure> requiredActions
        ) {
            this(requiredSectionIds, requiredActions, List.of(), false);
        }

        public List<ActionStructure> actionStructures() {
            return Stream.concat(requiredActions.stream(), optionalActions.stream())
                .toList();
        }

        /** 준비 분석 요청에 필수 섹션과 필수 동작이 모두 있는지 본다. */
        public boolean matches(PreparationAnalysisRequest request) {
            Set<String> sectionIds = request.sections().stream()
                .map(PreparationAnalysisRequest.Section::sectionId)
                .collect(Collectors.toSet());
            if (!sectionIds.containsAll(requiredSectionIds)) {
                return false;
            }
            return requiredActions.stream()
                .allMatch(required -> request.actionCandidatesInTraversalOrder().stream()
                    .anyMatch(candidate -> matches(required, candidate)));
        }

        private static boolean matches(ActionStructure required, PreparationAnalysisRequest.ActionCandidate candidate) {
            return required.structuralNames().stream().anyMatch(name -> StructuralNameMatcher.matches(
                    name, candidate.domId(), candidate.domName(), candidate.displayName()))
                && required.element() == candidate.element()
                && required.control() == candidate.control()
                && (required.requiredDomName() == null
                    || required.requiredDomName().equals(candidate.domName()));
        }
    }

    public record FieldsFingerprint(
        Set<String> requiredSectionIds,
        List<FieldStructure> requiredFields,
        @JsonInclude(JsonInclude.Include.NON_DEFAULT) boolean anySection
    ) {

        public FieldsFingerprint {
            if (requiredSectionIds == null
                || (!anySection && requiredSectionIds.isEmpty())
                || (anySection && !requiredSectionIds.isEmpty())
                || requiredFields == null
                || requiredFields.isEmpty()
                || requiredSectionIds.stream().anyMatch(CompanyFormPolicy::isBlank)
                || requiredFields.stream().anyMatch(Objects::isNull)) {
                invalidPolicy();
            }
            requiredSectionIds = Set.copyOf(requiredSectionIds);
            requiredFields = List.copyOf(requiredFields);
        }

        public FieldsFingerprint(
            Set<String> requiredSectionIds,
            List<FieldStructure> requiredFields
        ) {
            this(requiredSectionIds, requiredFields, false);
        }

        public static FieldsFingerprint anySections(List<FieldStructure> requiredFields) {
            return new FieldsFingerprint(Set.of(), requiredFields, true);
        }

        /** 필드 분석 요청에 필수 섹션과 필수 칸이 모두 있는지 본다. */
        public boolean matches(FieldsAnalysisRequest request) {
            Set<String> sectionIds = request.sections().stream()
                .map(FieldsAnalysisRequest.Section::sectionId)
                .collect(Collectors.toSet());
            if (!sectionIds.containsAll(requiredSectionIds)) {
                return false;
            }
            return requiredFields.stream()
                .allMatch(required -> request.fieldCandidatesInTraversalOrder().stream()
                    .anyMatch(candidate -> matches(required, candidate)));
        }

        private static boolean matches(FieldStructure required, FieldsAnalysisRequest.FieldCandidate candidate) {
            return StructuralNameMatcher.matches(
                    required.structuralName(), candidate.domId(), candidate.domName(), candidate.displayName())
                && required.element() == candidate.element()
                && required.control() == candidate.control();
        }
    }

    public record ActionStructure(
        List<String> structuralNames,
        PreparationAnalysisRequest.FormElement element,
        PreparationAnalysisRequest.FormControl control,
        @JsonInclude(JsonInclude.Include.NON_NULL) String requiredDomName
    ) {

        /** 후보의 요소, 컨트롤, 필수 DOM 이름이 이 구조와 같다. */
        public boolean matches(PreparationAnalysisRequest.ActionCandidate candidate) {
            return element == candidate.element()
                && control == candidate.control()
                && (requiredDomName == null || requiredDomName.equals(candidate.domName()));
        }

        public ActionStructure {
            if (structuralNames == null || structuralNames.isEmpty()
                || structuralNames.stream().anyMatch(CompanyFormPolicy::isBlank)
                || structuralNames.stream().distinct().count() != structuralNames.size()) {
                invalidPolicy();
            }
            structuralNames = List.copyOf(structuralNames);
            Objects.requireNonNull(element);
            Objects.requireNonNull(control);
            if (requiredDomName != null) {
                requireText(requiredDomName);
            }
        }

        public ActionStructure(
            List<String> structuralNames,
            PreparationAnalysisRequest.FormElement element,
            PreparationAnalysisRequest.FormControl control
        ) {
            this(structuralNames, element, control, null);
        }

        public ActionStructure(
            String structuralName,
            PreparationAnalysisRequest.FormElement element,
            PreparationAnalysisRequest.FormControl control
        ) {
            this(List.of(structuralName), element, control, null);
        }

        public ActionStructure(
            String structuralName,
            PreparationAnalysisRequest.FormElement element,
            PreparationAnalysisRequest.FormControl control,
            String requiredDomName
        ) {
            this(List.of(structuralName), element, control, requiredDomName);
        }

        public String structuralName() {
            return structuralNames.getFirst();
        }

        public static ActionStructure of(
            List<String> structuralNames,
            PreparationAnalysisRequest.FormElement element,
            PreparationAnalysisRequest.FormControl control
        ) {
            return new ActionStructure(structuralNames, element, control);
        }

        public static ActionStructure of(
            String structuralName,
            PreparationAnalysisRequest.FormElement element,
            PreparationAnalysisRequest.FormControl control
        ) {
            return new ActionStructure(structuralName, element, control);
        }
    }

    public record FieldStructure(
        String structuralName,
        FieldsAnalysisRequest.FormElement element,
        FieldsAnalysisRequest.FormControl control
    ) {

        public FieldStructure {
            requireText(structuralName);
            Objects.requireNonNull(element);
            Objects.requireNonNull(control);
        }
    }

    public record ActionRule(
        List<String> structuralNames,
        ActionKind kind,
        String targetSectionId,
        String profileFieldKey,
        String optionDisplayName,
        List<String> expectedFieldNames,
        List<String> selectableProfileValues,
        Map<String, String> revealedFieldBindings
    ) {

        public ActionRule {
            if (structuralNames == null || structuralNames.isEmpty()
                || structuralNames.stream().anyMatch(CompanyFormPolicy::isBlank)
                || structuralNames.stream().distinct().count() != structuralNames.size()) {
                invalidPolicy();
            }
            structuralNames = List.copyOf(structuralNames);
            Objects.requireNonNull(kind);
            if (expectedFieldNames != null && (expectedFieldNames.isEmpty()
                || expectedFieldNames.stream().anyMatch(CompanyFormPolicy::isBlank)
                || expectedFieldNames.stream().distinct().count() != expectedFieldNames.size())) {
                invalidPolicy();
            }
            if (selectableProfileValues != null && (selectableProfileValues.isEmpty()
                || selectableProfileValues.stream().anyMatch(CompanyFormPolicy::isBlank)
                || selectableProfileValues.stream().distinct().count() != selectableProfileValues.size())) {
                invalidPolicy();
            }
            revealedFieldBindings = revealedFieldBindings == null ? null : Map.copyOf(revealedFieldBindings);
        }

        public ActionRule(
            String structuralName,
            ActionKind kind,
            String targetSectionId,
            String profileFieldKey,
            String optionDisplayName,
            List<String> expectedFieldNames
        ) {
            this(List.of(structuralName), kind, targetSectionId, profileFieldKey, optionDisplayName, expectedFieldNames, null, null);
        }

        public ActionRule(
            String structuralName,
            ActionKind kind,
            String targetSectionId,
            String profileFieldKey,
            String optionDisplayName,
            List<String> expectedFieldNames,
            List<String> selectableProfileValues
        ) {
            this(List.of(structuralName), kind, targetSectionId, profileFieldKey, optionDisplayName, expectedFieldNames,
                selectableProfileValues, null);
        }

        public ActionRule(
            String structuralName,
            ActionKind kind,
            String targetSectionId,
            String profileFieldKey,
            String optionDisplayName,
            List<String> expectedFieldNames,
            List<String> selectableProfileValues,
            Map<String, String> revealedFieldBindings
        ) {
            this(List.of(structuralName), kind, targetSectionId, profileFieldKey, optionDisplayName, expectedFieldNames,
                selectableProfileValues, revealedFieldBindings);
        }

        public ActionRule(
            List<String> structuralNames,
            ActionKind kind,
            String targetSectionId,
            String profileFieldKey,
            String optionDisplayName,
            List<String> expectedFieldNames,
            List<String> selectableProfileValues
        ) {
            this(structuralNames, kind, targetSectionId, profileFieldKey, optionDisplayName, expectedFieldNames,
                selectableProfileValues, null);
        }

        public ActionRule(List<String> structuralNames, ActionKind kind, String targetSectionId) {
            this(structuralNames, kind, targetSectionId, null, null, null, null, null);
        }

        public String structuralName() {
            return structuralNames.getFirst();
        }

        public ActionRule(String structuralName, ActionKind kind, String targetSectionId) {
            this(structuralName, kind, targetSectionId, null, null, null);
        }

        public ActionRule(String structuralName, ActionKind kind, String targetSectionId, String profileFieldKey) {
            this(structuralName, kind, targetSectionId, profileFieldKey, null, null);
        }

        public ActionRule(
            String structuralName,
            ActionKind kind,
            String targetSectionId,
            String profileFieldKey,
            String optionDisplayName
        ) {
            this(structuralName, kind, targetSectionId, profileFieldKey, optionDisplayName, null);
        }
    }

    public record FieldRule(
        String structuralName,
        FieldsAnalysisRequest.FormElement element,
        FieldsAnalysisRequest.FormControl control,
        ValueBinding valueBinding,
        boolean allowReadonlyWrite,
        @JsonInclude(JsonInclude.Include.NON_NULL) String requiredDomName,
        @JsonInclude(JsonInclude.Include.NON_NULL) String requiredItemGroupId,
        @JsonInclude(JsonInclude.Include.NON_NULL) Boolean enabledOnly
    ) {

        /** 후보에 이 규칙으로 쓸 수 있다. 활성 칸 전용 규칙은 비활성 후보를 거른다. */
        public boolean fits(FieldsAnalysisRequest.FieldCandidate candidate) {
            if (Boolean.TRUE.equals(enabledOnly) && Boolean.TRUE.equals(candidate.disabled())) {
                return false;
            }
            return element == candidate.element() && control == candidate.control();
        }

        public FieldRule(
            String structuralName,
            FieldsAnalysisRequest.FormElement element,
            FieldsAnalysisRequest.FormControl control,
            ValueBinding valueBinding,
            boolean allowReadonlyWrite,
            String requiredDomName,
            String requiredItemGroupId
        ) {
            this(structuralName, element, control, valueBinding, allowReadonlyWrite,
                requiredDomName, requiredItemGroupId, null);
        }

        public FieldRule(
            String structuralName,
            FieldsAnalysisRequest.FormElement element,
            FieldsAnalysisRequest.FormControl control,
            ValueBinding valueBinding,
            boolean allowReadonlyWrite,
            String requiredDomName
        ) {
            this(
                structuralName, element, control, valueBinding,
                allowReadonlyWrite, requiredDomName, null
            );
        }

        public FieldRule(
            String structuralName,
            FieldsAnalysisRequest.FormElement element,
            FieldsAnalysisRequest.FormControl control,
            ValueBinding valueBinding,
            boolean allowReadonlyWrite
        ) {
            this(structuralName, element, control, valueBinding, allowReadonlyWrite, null, null);
        }

        public FieldRule(
            String structuralName,
            FieldsAnalysisRequest.FormElement element,
            FieldsAnalysisRequest.FormControl control,
            String profileFieldKey
        ) {
            this(structuralName, element, control, new DirectBinding(profileFieldKey), false, null);
        }

        public FieldRule(
            String structuralName,
            FieldsAnalysisRequest.FormElement element,
            FieldsAnalysisRequest.FormControl control,
            String profileFieldKey,
            boolean allowReadonlyWrite
        ) {
            this(
                structuralName,
                element,
                control,
                new DirectBinding(profileFieldKey),
                allowReadonlyWrite,
                null,
                null
            );
        }

        public FieldRule(
            String structuralName,
            FieldsAnalysisRequest.FormElement element,
            FieldsAnalysisRequest.FormControl control,
            ValueBinding valueBinding
        ) {
            this(structuralName, element, control, valueBinding, false, null, null);
        }

        public String profileFieldKey() {
            return valueBinding.directProfileKey().orElse(null);
        }

        public FieldRule {
            requireText(structuralName);
            Objects.requireNonNull(element);
            Objects.requireNonNull(control);
            Objects.requireNonNull(valueBinding);
            if (requiredDomName != null) {
                requireText(requiredDomName);
            }
            if (requiredItemGroupId != null) {
                requireText(requiredItemGroupId);
            }
            if (allowReadonlyWrite
                && (element != FieldsAnalysisRequest.FormElement.INPUT
                    || control != FieldsAnalysisRequest.FormControl.TEXT)) {
                invalidPolicy();
            }
        }
    }

    public enum ActionKind {
        SEARCH_ADDRESS,
        REVEAL,
        ADD,
        SELECT_OPTION,
        CHOOSE_RADIO
    }
}
