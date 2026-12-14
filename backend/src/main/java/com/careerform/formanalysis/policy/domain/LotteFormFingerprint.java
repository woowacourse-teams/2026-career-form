package com.careerform.formanalysis.policy.domain;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.FieldCandidate;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest.ActionCandidate;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.FieldRule;

/**
 * 롯데 지원서는 개인정보·이력사항이 단계별 화면이라 한 요청에 보이는 단계 섹션 하나만 온다.
 * 허용하는 칸과 행 추가 버튼은 정책의 규칙에서 가져온다.
 */
public final class LotteFormFingerprint {
    public static final String PERSONAL_SECTION = "lotte-personal";
    public static final String HISTORY_SECTION = "lotte-history";
    private static final String PERSONAL_PREFIX = "lotte.personal.";
    private static final String REQUIRED_PERSONAL_FIELD = "lotte.personal.englishName";

    boolean matches(CompanyFormPolicy policy, FieldsAnalysisRequest request) {
        if (request.sections().size() != 1) return false;
        FieldsAnalysisRequest.Section section = request.sections().getFirst();
        if (!stepSection(section.sectionId(), section.parentSectionId(), section.items())) return false;
        Map<String, FieldRule> rules = policy.fieldRules().stream()
            .collect(Collectors.toMap(FieldRule::structuralName, Function.identity()));
        Set<String> names = new HashSet<>();
        boolean known = section.fields().stream()
            .allMatch(field -> knownField(rules, field, section.sectionId()) && names.add(field.domName()));
        return known && (!PERSONAL_SECTION.equals(section.sectionId()) || names.contains(REQUIRED_PERSONAL_FIELD));
    }

    boolean matches(CompanyFormPolicy policy, PreparationAnalysisRequest request) {
        if (request.sections().size() != 1) return false;
        PreparationAnalysisRequest.Section section = request.sections().getFirst();
        if (!stepSection(section.sectionId(), section.parentSectionId(), section.items())) return false;
        if (PERSONAL_SECTION.equals(section.sectionId())) return section.actionCandidates().isEmpty();
        Set<String> actions = policy.actionRules().stream()
            .flatMap(rule -> rule.structuralNames().stream())
            .collect(Collectors.toSet());
        Set<String> names = new HashSet<>();
        return section.actionCandidates().stream()
            .allMatch(action -> knownAction(actions, action) && names.add(action.domName()));
    }

    private static boolean stepSection(String sectionId, String parentSectionId, List<?> items) {
        return (PERSONAL_SECTION.equals(sectionId) || HISTORY_SECTION.equals(sectionId))
            && parentSectionId == null
            && (items == null || items.isEmpty());
    }

    private static boolean knownField(Map<String, FieldRule> rules, FieldCandidate field, String sectionId) {
        String name = field.domName();
        if (name == null || !name.equals(field.domId())) return false;
        if (PERSONAL_SECTION.equals(sectionId) != name.startsWith(PERSONAL_PREFIX)) return false;
        FieldRule rule = rules.get(name);
        return rule != null
            && rule.fits(field)
            && field.visibility() == FieldsAnalysisRequest.Visibility.VISIBLE
            && !Boolean.TRUE.equals(field.disabled())
            && !Boolean.TRUE.equals(field.readonly())
            && !Boolean.TRUE.equals(field.inert());
    }

    private static boolean knownAction(Set<String> actions, ActionCandidate action) {
        return action.domName() != null
            && actions.contains(action.domName())
            && action.domName().equals(action.domId())
            && action.element() == PreparationAnalysisRequest.FormElement.BUTTON
            && action.control() == PreparationAnalysisRequest.FormControl.BUTTON
            && action.visibility() == PreparationAnalysisRequest.Visibility.VISIBLE
            && !Boolean.TRUE.equals(action.disabled());
    }
}
