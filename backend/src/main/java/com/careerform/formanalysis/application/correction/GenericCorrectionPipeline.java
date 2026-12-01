package com.careerform.formanalysis.application.correction;

import static com.careerform.formanalysis.application.correction.GenericMappingSupport.allFields;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.careerform.formanalysis.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.api.dto.request.GenericFieldsRequest.FieldCandidate;
import com.careerform.formanalysis.api.dto.request.GenericFieldsRequest.Section;
import com.careerform.formanalysis.api.dto.response.GenericFieldsResponse.Inference;
import com.careerform.formanalysis.domain.SupportedProfileFields;
import com.careerform.formanalysis.infrastructure.llm.ChoiceFieldResolver.Mapping;

/** 범용 칸 보정 규칙을 정해진 순서로 적용한다. 순서가 결과를 바꾼다. */
public final class GenericCorrectionPipeline {

    private final GenericKeyRules keyRules;
    private final GenericPersonalRules personalRules;
    private final GenericAdmissionRule admissionRule;
    private final GenericPairedDateRule pairedDateRule;

    public GenericCorrectionPipeline(SupportedProfileFields supportedProfileFields) {
        this.keyRules = new GenericKeyRules(supportedProfileFields);
        this.personalRules = new GenericPersonalRules(supportedProfileFields);
        this.admissionRule = new GenericAdmissionRule(supportedProfileFields);
        this.pairedDateRule = new GenericPairedDateRule(supportedProfileFields);
    }

    /** 어떤 칸이 추론으로 정해졌는지. */
    public record Inferences(Set<String> pairedDates, Map<String, Inference> resultTargets) {

        public Inference of(String candidateId) {
            if (pairedDates.contains(candidateId)) {
                return Inference.PAIRED_DATE;
            }
            return resultTargets.get(candidateId);
        }
    }

    /** 모델에 묻기 전에 구조만으로 정해지는 답을 먼저 둔다. */
    public void beforeModel(GenericFieldsRequest request, Map<String, Mapping> mappings) {
        keyRules.applyCertificateDates(request, mappings);
    }

    /** 모델의 답을 보정하고 남은 칸을 추론한다. */
    public Inferences afterModel(GenericFieldsRequest request, Map<String, Mapping> mappings) {
        keyRules.applyStructureKeys(request, mappings);
        keyRules.applyCertificateNumbers(request, mappings);
        for (Section section : request.sections()) {
            List<FieldCandidate> candidates = allFields(section);
            personalRules.apply(section, candidates, mappings);
            admissionRule.apply(section, candidates, mappings);
            GenericAbstainRules.dropStatusOnNonYesNoChoices(candidates, mappings);
        }
        GenericAbstainRules.keepNamesOutOfTextAreas(request, mappings);
        Set<String> inferred = new HashSet<>();
        Map<String, Inference> resultTargets = new HashMap<>();
        for (Section section : request.sections()) {
            pairedDateRule.infer(section.fields(), mappings, inferred);
            GenericLanguageResultRule.mark(section.fields(), mappings, resultTargets);
            if (section.items() != null) {
                section.items().forEach(item -> {
                    pairedDateRule.infer(item.fields(), mappings, inferred);
                    GenericLanguageResultRule.mark(item.fields(), mappings, resultTargets);
                });
            }
        }
        return new Inferences(inferred, resultTargets);
    }
}
