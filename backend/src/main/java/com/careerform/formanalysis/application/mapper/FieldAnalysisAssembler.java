package com.careerform.formanalysis.application.mapper;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.domain.FieldInteractionPolicy;
import com.careerform.formanalysis.domain.FieldInteractionPolicy.Decision;
import com.careerform.formanalysis.application.port.FieldMappingResolver.Match;
import com.careerform.formanalysis.application.port.FieldMappingResolver.NoMatch;
import com.careerform.formanalysis.application.port.FieldMappingResolver.Resolution;
import com.careerform.formanalysis.application.port.FieldMappingResolver.Result;
import com.careerform.formanalysis.application.port.FieldMappingResolver.ValueBinding;
import com.careerform.formanalysis.domain.SupportedProfileFields;
import com.careerform.formanalysis.api.dto.request.FieldsAnalysisRequest;
import com.careerform.formanalysis.api.dto.request.FieldsAnalysisRequest.FieldCandidate;
import com.careerform.formanalysis.api.dto.response.FieldsAnalysisResponse.AutofillPolicy;
import com.careerform.formanalysis.api.dto.response.FieldsAnalysisResponse.FieldAnalysis;
import com.careerform.formanalysis.api.dto.response.FieldsAnalysisResponse.MappingStatus;
import com.careerform.formanalysis.api.dto.response.FieldsAnalysisResponse.MatchType;
import com.careerform.formanalysis.api.dto.response.FieldsAnalysisResponse.MatchedFieldAnalysis;
import com.careerform.formanalysis.api.dto.response.FieldsAnalysisResponse.NoMatchFieldAnalysis;
import com.careerform.formanalysis.api.dto.response.FieldsAnalysisResponse.WriteCommand;

import org.springframework.stereotype.Component;

/** 답을 요청의 후보 순서대로 필드별 분석 결과로 옮긴다. */
@Component
@RequiredArgsConstructor
public final class FieldAnalysisAssembler {

    private final FieldInteractionPolicy interactionPolicy;
    private final SupportedProfileFields supportedProfileFields;

    public List<FieldAnalysis> inRequestOrder(
        FieldsAnalysisRequest request,
        Resolution resolution,
        MappingStatus mappingStatus,
        boolean greeting
    ) {
        Map<String, Result> mappings = new HashMap<>();
        for (Result result : resolution.results()) {
            mappings.put(result.candidateId(), result);
        }
        return request.fieldCandidatesInTraversalOrder().stream()
            .map(candidate -> toAnalysis(
                candidate,
                mappings.get(candidate.candidateId()),
                mappingStatus,
                request.supportedWriteCommands(), greeting
            ))
            .toList();
    }

    private FieldAnalysis toAnalysis(
        FieldCandidate candidate,
        Result mapping,
        MappingStatus mappingStatus,
        List<WriteCommand> supportedWriteCommands,
        boolean greeting
    ) {
        Decision decision = decide(candidate, mapping, mappingStatus, supportedWriteCommands, greeting);
        if (mapping instanceof NoMatch) {
            return new NoMatchFieldAnalysis(
                candidate.candidateId(),
                MatchType.NO_MATCH,
                mappingStatus,
                decision.interactionStatus(),
                decision.reasonCodes()
            );
        }
        Match match = (Match) mapping;
        AutofillPolicy autofillPolicy = autofillPolicy(match.valueBinding());
        return new MatchedFieldAnalysis(
            candidate.candidateId(),
            MatchType.MATCH,
            match.valueBinding(),
            autofillPolicy,
            mappingStatus,
            decision.interactionStatus(),
            decision.writePlan()
        );
    }

    private Decision decide(
        FieldCandidate candidate,
        Result mapping,
        MappingStatus mappingStatus,
        List<WriteCommand> supportedWriteCommands,
        boolean greeting
    ) {
        if (greeting) {
            return interactionPolicy.evaluateGreeting(candidate, mapping, supportedWriteCommands);
        }
        boolean suggested = mappingStatus == MappingStatus.LLM_SUGGESTED;
        return interactionPolicy.evaluate(candidate, mapping, suggested, supportedWriteCommands);
    }

    private AutofillPolicy autofillPolicy(ValueBinding binding) {
        if (binding == null || binding.profileFieldKey() == null) {
            return AutofillPolicy.ALLOWED;
        }
        return supportedProfileFields.policyOf(binding.profileFieldKey()).orElseThrow();
    }
}
