package com.careerform.formanalysis.adapter.field.application.mapper;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.FieldCandidate;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest;
import com.careerform.formanalysis.adapter.field.api.dto.response.FieldsAnalysisResponse.FieldAnalysis;
import com.careerform.formanalysis.adapter.field.api.dto.response.FieldsAnalysisResponse.MappingStatus;
import com.careerform.formanalysis.adapter.field.api.dto.response.FieldsAnalysisResponse.MatchType;
import com.careerform.formanalysis.adapter.field.api.dto.response.FieldsAnalysisResponse.MatchedFieldAnalysis;
import com.careerform.formanalysis.adapter.field.api.dto.response.FieldsAnalysisResponse.NoMatchFieldAnalysis;
import com.careerform.formanalysis.adapter.field.api.dto.response.FieldsAnalysisResponse.WritePlan;
import com.careerform.formanalysis.adapter.field.application.resolver.FieldMappingResolver.Resolution;
import com.careerform.formanalysis.common.domain.FieldInteractionPolicy.Decision;
import com.careerform.formanalysis.common.domain.FieldInteractionPolicy;
import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.common.domain.binding.ValueBinding;
import com.careerform.formanalysis.common.domain.decision.AutofillPolicy;
import com.careerform.formanalysis.common.domain.decision.WriteCommand;
import com.careerform.formanalysis.common.domain.match.Match;
import com.careerform.formanalysis.common.domain.match.Result;

/** 답을 요청의 후보 순서대로 필드별 분석 결과로 옮긴다. */
@Component
@RequiredArgsConstructor
public final class FieldsAnalysisMapper {

    private final FieldInteractionPolicy interactionPolicy;
    private final ProfileFields profileFields;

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
        if (!mapping.matched()) {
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
            writePlan(decision.writeCommand())
        );
    }

    private static WritePlan writePlan(WriteCommand command) {
        return command == null ? null : WritePlan.from(command);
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
        return profileFields.policyOf(binding.profileFieldKey()).orElseThrow();
    }
}
