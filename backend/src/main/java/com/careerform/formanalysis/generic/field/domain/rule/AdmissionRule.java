package com.careerform.formanalysis.generic.field.domain.rule;

import static com.careerform.formanalysis.generic.field.domain.rule.RuleConditions.abstained;

import java.util.List;
import java.util.Map;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.FieldCandidate;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Item;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Section;
import com.careerform.formanalysis.generic.field.domain.FieldMapping;
import com.careerform.formanalysis.generic.field.domain.GenericProfileSemantics;

/** 입학·편입 선택칸의 키를 같은 항목의 학력 기록으로 정한다. */
@RequiredArgsConstructor
public final class AdmissionRule {

    private final ProfileFields profileFields;

    /** 입학·편입 두 선택지만 가진 입학구분 칸은 같은 항목(없으면 같은 섹션)의 학력 기록으로 편입유무·입학유형 키를 정한다. */
    public void apply(
        Section section,
        List<FieldCandidate> candidates,
        Map<String, FieldMapping> mappings
    ) {
        if (!"EDUCATION".equals(section.category())) {
            return;
        }
        for (FieldCandidate candidate : candidates) {
            FieldMapping current = mappings.get(candidate.candidateId());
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
            if (key != null && profileFields.contains(key)) {
                mappings.put(candidate.candidateId(), new FieldMapping(key, 1.0, current.categoryConfirmed(), null));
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
        Map<String, FieldMapping> mappings
    ) {
        boolean university = false;
        boolean graduate = false;
        for (FieldCandidate sibling : siblings) {
            FieldMapping mapping = mappings.get(sibling.candidateId());
            String key = sibling == candidate || mapping == null ? null : mapping.profileFieldKey();
            university |= key != null && key.startsWith("education.university.");
            graduate |= key != null && key.startsWith("education.graduateSchool.");
        }
        if (university == graduate) {
            return null;
        }
        return university ? "education.university.transferStatus" : "education.graduateSchool.admissionType";
    }
}
