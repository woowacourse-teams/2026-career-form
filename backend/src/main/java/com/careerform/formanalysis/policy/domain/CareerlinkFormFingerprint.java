package com.careerform.formanalysis.policy.domain;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.FieldCandidate;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.Visibility;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.FieldRule;

/**
 * 커리어링크 확장은 기본정보 섹션 하나만 보낸다. 회사마다 칸 구성이 달라 필수 칸은 두지 않고,
 * 정책에 없는 칸이 오면 맞지 않는 구조로 본다. 학력·경력 같은 구역은 확장이 화면에서 직접 처리한다.
 */
public final class CareerlinkFormFingerprint {
    public static final String PERSONAL_SECTION = "careerlink-personal";

    boolean matches(CompanyFormPolicy policy, FieldsAnalysisRequest request) {
        if (request.sections().size() != 1) {
            return false;
        }
        FieldsAnalysisRequest.Section section = request.sections().getFirst();
        if (!personalSection(section.sectionId(), section.parentSectionId(), section.items())) {
            return false;
        }
        Map<String, FieldRule> rules = policy.fieldRules().stream()
            .collect(Collectors.toMap(FieldRule::structuralName, Function.identity()));
        Set<String> names = new HashSet<>();
        return section.fields().stream()
            .allMatch(field -> knownField(rules, field) && names.add(field.domName()));
    }

    boolean matches(PreparationAnalysisRequest request) {
        if (request.sections().size() != 1) {
            return false;
        }
        PreparationAnalysisRequest.Section section = request.sections().getFirst();
        return personalSection(section.sectionId(), section.parentSectionId(), section.items())
            && section.actionCandidates().isEmpty();
    }

    private static boolean personalSection(String sectionId, String parentSectionId, List<?> items) {
        return PERSONAL_SECTION.equals(sectionId)
            && parentSectionId == null
            && (items == null || items.isEmpty());
    }

    private static boolean knownField(Map<String, FieldRule> rules, FieldCandidate field) {
        String name = field.domName();
        if (name == null || !name.equals(field.domId())) {
            return false;
        }
        FieldRule rule = rules.get(name);
        return rule != null && rule.fits(field) && writable(field);
    }

    private static boolean writable(FieldCandidate field) {
        return field.visibility() == Visibility.VISIBLE
            && !Boolean.TRUE.equals(field.disabled())
            && !Boolean.TRUE.equals(field.readonly())
            && !Boolean.TRUE.equals(field.inert());
    }
}
