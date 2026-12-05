package com.careerform.formanalysis.generic.field.domain.rule;

import static com.careerform.formanalysis.generic.field.domain.rule.RuleConditions.allFields;

import java.util.List;
import java.util.Map;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.FieldCandidate;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Section;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.generic.field.domain.FieldMapping;
import com.careerform.formanalysis.generic.field.domain.GenericProfileSemantics;

/** 칸의 구조와 라벨만으로 프로필 키가 정해지는 경우를 반영한다. */
@RequiredArgsConstructor
public final class StructuralKeyRule {

    private final ProfileFields profileFields;

    public void applyCertificateDates(GenericFieldsRequest request, Map<String, FieldMapping> mappings) {
        for (Section section : request.sections()) {
            List<FieldCandidate> candidates = allFields(section);
            for (FieldCandidate candidate : candidates) {
                String key = GenericProfileSemantics.certificateDateKey(section.category(), candidate);
                if (key != null) {
                    mappings.put(candidate.candidateId(), new FieldMapping(key, 1.0, true, null));
                }
            }
        }
    }

    public void applyStructureKeys(GenericFieldsRequest request, Map<String, FieldMapping> mappings) {
        for (Section section : request.sections()) {
            List<FieldCandidate> candidates = allFields(section);
            for (FieldCandidate candidate : candidates) {
                String key = GenericProfileSemantics.choiceKey(section.displayName(), candidate);
                if (key != null && profileFields.contains(key)) {
                    mappings.put(candidate.candidateId(), new FieldMapping(key, 1.0, true, null));
                }
            }
            for (FieldCandidate candidate : candidates) {
                String military = GenericProfileSemantics.militaryKey(section.category(), section.displayName(),
                    candidate);
                FieldMapping current = mappings.get(candidate.candidateId());
                // 합성 선택지는 병역 상태를 직접 밝힌다. 모델이 다른 병역 키를 준 경우도 바로잡는다.
                if (military != null && profileFields.contains(military) && (current == null
                    || current.binding() == null && current.reason() == null && (current.profileFieldKey() == null
                        || current.profileFieldKey().startsWith("military.")))) {
                    mappings.put(candidate.candidateId(),
                        new FieldMapping(military, 1.0, current == null || current.categoryConfirmed(), null));
                }
            }
            for (FieldCandidate candidate : candidates) {
                String key = GenericProfileSemantics.englishNameKey(section.category(), candidate);
                FieldMapping current = mappings.get(candidate.candidateId());
                // 명시된 단일 성·이름 라벨은 전체 영문 이름 조합 판정보다 구체적이다.
                if (key != null && profileFields.contains(key) && (current == null
                    || current.profileFieldKey() == null && current.reason() == null
                        && (current.binding() == null || current.nameRecipe()
                            .filter(recipe -> recipe.name().startsWith("ENGLISH_FULL_NAME")).isPresent()))) {
                    mappings.put(candidate.candidateId(),
                        new FieldMapping(key, 1.0, current == null || current.categoryConfirmed(), null));
                }
            }
        }
    }

    public void applyCertificateNumbers(GenericFieldsRequest request, Map<String, FieldMapping> mappings) {
        for (Section section : request.sections()) {
            List<FieldCandidate> candidates = allFields(section);
            for (FieldCandidate candidate : candidates) {
                FieldMapping current = mappings.get(candidate.candidateId());
                if (current != null && (current.binding() != null || current.reason() != null)) {
                    continue;
                }
                String key = GenericProfileSemantics.certificateNumberKey(section.category(), candidate,
                    current == null ? null : current.profileFieldKey());
                if (key != null && profileFields.contains(key)) {
                    mappings.put(candidate.candidateId(),
                        new FieldMapping(key, 1.0, current == null || current.categoryConfirmed(), null));
                }
            }
        }
    }
}
