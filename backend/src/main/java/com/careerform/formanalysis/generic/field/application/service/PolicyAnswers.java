package com.careerform.formanalysis.generic.field.application.service;

import static com.careerform.formanalysis.generic.field.domain.rule.RuleConditions.allFields;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import com.careerform.formanalysis.common.domain.SectionCategories;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.FieldCandidate;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Section;
import com.careerform.formanalysis.generic.field.application.port.PolicyLookup;
import com.careerform.formanalysis.generic.field.domain.FieldMapping;
import com.careerform.formanalysis.generic.field.domain.decision.Inference;
import com.careerform.formanalysis.generic.field.domain.rule.CorrectionPipeline.Inferences;
import com.careerform.formanalysis.generic.field.domain.signature.SectionContext;
import com.careerform.formanalysis.generic.field.domain.sitepolicy.FieldAnswer;
import com.careerform.formanalysis.generic.field.domain.sitepolicy.FieldDecision;

/**
 * 요청 하나에서 사이트 정책이 정해 둔 칸의 답.
 * 보정 전에는 AI의 답이 들어가던 자리에 관측 때의 답과 확신도를 두어 보정이 관측 때와 같게 돌게 하고,
 * 보정이 끝난 뒤에는 그 칸을 사람의 결정으로 고정한다.
 */
final class PolicyAnswers {

    private final Map<String, FieldDecision> decisions;
    private final Map<String, FieldMapping> aiSlot;

    private PolicyAnswers(Map<String, FieldDecision> decisions, Map<String, FieldMapping> aiSlot) {
        this.decisions = Map.copyOf(decisions);
        this.aiSlot = Map.copyOf(aiSlot);
    }

    static PolicyAnswers of(PolicyLookup lookup, GenericFieldsRequest request, SectionCategories categories) {
        Map<String, Section> sectionsById = new HashMap<>();
        request.sections().forEach(section -> sectionsById.put(section.sectionId(), section));
        Map<String, FieldDecision> decisions = new HashMap<>();
        Map<String, FieldMapping> aiSlot = new HashMap<>();
        for (Section section : request.sections()) {
            // 범주 확정 여부는 분석기가 AI의 답에 붙이던 값과 같게 만든다.
            boolean confirmed = SectionContext.of(section, sectionsById.get(section.parentSectionId()), categories)
                .confirmed();
            for (FieldCandidate candidate : allFields(section)) {
                lookup.decisionOf(candidate.candidateId()).ifPresent(decision -> {
                    decisions.put(candidate.candidateId(), decision);
                    aiSlot.put(candidate.candidateId(), observed(decision, confirmed));
                });
            }
        }
        return new PolicyAnswers(decisions, aiSlot);
    }

    /** 정책이 정해 AI에 묻지 않는 칸. */
    Set<String> candidateIds() {
        return decisions.keySet();
    }

    /** AI의 답이 들어가던 자리에 둘 값. 관측 때의 AI 자리의 답과 그 확신도의 최솟값이다. */
    Map<String, FieldMapping> aiSlot() {
        return aiSlot;
    }

    /** 보정이 끝난 답에서 정책이 정한 칸만 사람의 결정으로 바꾼 답. 보정이 그 칸에 무엇을 넣었든 바꾼다. */
    Map<String, FieldMapping> fixed(Map<String, FieldMapping> corrected) {
        Map<String, FieldMapping> fixed = new HashMap<>(corrected);
        decisions.forEach((candidateId, decision) -> fixed.put(candidateId,
            decided(decision, categoryConfirmed(corrected, candidateId))));
        return fixed;
    }

    /** 보정이 붙인 추론 표시에서 정책이 정한 칸만 사람이 본 표시로 바꾼다. */
    Inferences fixed(Inferences inferences) {
        Map<String, Inference> shown = new HashMap<>();
        decisions.forEach((candidateId, decision) -> {
            Inference inference = decision.fixedAnswer().inference();
            if (inference != null) {
                shown.put(candidateId, inference);
            }
        });
        return inferences.fixed(decisions.keySet(), shown);
    }

    private boolean categoryConfirmed(Map<String, FieldMapping> corrected, String candidateId) {
        FieldMapping mapping = corrected.getOrDefault(candidateId, aiSlot.get(candidateId));
        return mapping.categoryConfirmed();
    }

    private static FieldMapping observed(FieldDecision decision, boolean confirmed) {
        FieldAnswer answer = decision.aiAnswer();
        return new FieldMapping(answer.profileFieldKey(), decision.aiConfidence(), confirmed, null, answer.binding());
    }

    private static FieldMapping decided(FieldDecision decision, boolean confirmed) {
        FieldAnswer answer = decision.fixedAnswer();
        return new FieldMapping(answer.profileFieldKey(), decision.fixedConfidence(), confirmed, null,
            answer.binding());
    }
}
