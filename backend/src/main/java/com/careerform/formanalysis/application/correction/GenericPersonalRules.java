package com.careerform.formanalysis.application.correction;

import static com.careerform.formanalysis.application.correction.GenericMappingSupport.abstained;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.domain.GenericProfileSemantics;
import com.careerform.formanalysis.application.port.FieldMappingResolver.DerivedRecipe;
import com.careerform.formanalysis.api.dto.request.GenericFieldsRequest.FieldCandidate;
import com.careerform.formanalysis.api.dto.request.GenericFieldsRequest.Section;
import com.careerform.formanalysis.infrastructure.llm.ChoiceFieldResolver.Mapping;
import com.careerform.formanalysis.api.dto.response.GenericFieldsResponse.DatePart;
import com.careerform.formanalysis.api.dto.response.GenericFieldsResponse.DatePartBinding;
import com.careerform.formanalysis.api.dto.response.GenericFieldsResponse.NameBinding;

import com.careerform.formanalysis.domain.SupportedProfileFields;

/** 이름, 생년월일, 보훈·장애 칸을 칸 자신의 라벨과 구조로 정한다. */
@RequiredArgsConstructor
public final class GenericPersonalRules {

    private static final String BIRTH_DATE = "personal.personal.birthDate";
    /** 모델 판단이 자동 기입 기준보다 낮으면 칸 구조로 정한 규칙이 대신 정한다. */
    private static final double MODEL_SURE_CONFIDENCE = 0.8;

    private final SupportedProfileFields supportedProfileFields;

    /** 이름 한 칸·생년월일 선택칸·보훈장애 상세칸을 칸 자신의 라벨과 구조로 정한다. 모델이 정한 다른 범주 키는 덮어쓰지 않는다. */
    public void apply(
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
}
