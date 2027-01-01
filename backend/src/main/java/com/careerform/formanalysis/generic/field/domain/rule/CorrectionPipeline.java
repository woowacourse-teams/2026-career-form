package com.careerform.formanalysis.generic.field.domain.rule;

import static com.careerform.formanalysis.generic.field.domain.rule.RuleConditions.allFields;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.FieldCandidate;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Section;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.generic.field.domain.FieldMapping;
import com.careerform.formanalysis.generic.field.domain.decision.Inference;

/** 범용 칸 보정 규칙을 정해진 순서로 적용한다. 순서가 결과를 바꾼다. */
public final class CorrectionPipeline {

    private final StructuralKeyRule keyRules;
    private final PersonalFieldRule personalRules;
    private final AdmissionRule admissionRule;
    private final PairedDateRule pairedDateRule;

    public CorrectionPipeline(ProfileFields profileFields) {
        this.keyRules = new StructuralKeyRule(profileFields);
        this.personalRules = new PersonalFieldRule(profileFields);
        this.admissionRule = new AdmissionRule(profileFields);
        this.pairedDateRule = new PairedDateRule(profileFields);
    }

    /** 어떤 칸이 추론으로 정해졌는지. */
    public record Inferences(Set<String> pairedDates, Map<String, Inference> resultTargets) {

        public Inference of(String candidateId) {
            if (pairedDates.contains(candidateId)) {
                return Inference.PAIRED_DATE;
            }
            return resultTargets.get(candidateId);
        }

        /** 고른 칸의 추론 표시를 보정 결과와 상관없이 정해 둔 표시로 바꾼다. 정해 둔 표시가 없는 칸은 표시를 뗀다. */
        public Inferences fixed(Set<String> candidateIds, Map<String, Inference> marks) {
            Set<String> paired = new HashSet<>(pairedDates);
            paired.removeAll(candidateIds);
            Map<String, Inference> targets = new HashMap<>(resultTargets);
            targets.keySet().removeAll(candidateIds);
            targets.putAll(marks);
            return new Inferences(paired, targets);
        }
    }

    /** 모델에 묻기 전에 구조만으로 정해지는 답을 먼저 둔다. */
    public void beforeModel(GenericFieldsRequest request, Map<String, FieldMapping> mappings) {
        keyRules.applyCertificateDates(request, mappings);
    }

    /** 모델의 답을 보정하고 남은 칸을 추론한다. */
    public Inferences afterModel(GenericFieldsRequest request, Map<String, FieldMapping> mappings) {
        keyRules.applyStructureKeys(request, mappings);
        keyRules.applyCertificateNumbers(request, mappings);
        for (Section section : request.sections()) {
            List<FieldCandidate> candidates = allFields(section);
            personalRules.apply(section, candidates, mappings);
            admissionRule.apply(section, candidates, mappings);
            AbstainRule.dropStatusOnNonYesNoChoices(candidates, mappings);
        }
        AbstainRule.keepNamesOutOfTextAreas(request, mappings);
        Set<String> inferred = new HashSet<>();
        Map<String, Inference> resultTargets = new HashMap<>();
        for (Section section : request.sections()) {
            pairedDateRule.infer(section.fields(), mappings, inferred);
            LanguageResultRule.mark(section.fields(), mappings, resultTargets);
            if (section.items() != null) {
                section.items().forEach(item -> {
                    pairedDateRule.infer(item.fields(), mappings, inferred);
                    LanguageResultRule.mark(item.fields(), mappings, resultTargets);
                });
            }
        }
        return new Inferences(inferred, resultTargets);
    }
}
