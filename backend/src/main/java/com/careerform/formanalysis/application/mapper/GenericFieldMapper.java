package com.careerform.formanalysis.application.mapper;

import java.util.List;
import java.util.Map;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.api.dto.request.GenericFieldsRequest.FieldCandidate;
import com.careerform.formanalysis.api.dto.response.GenericFieldsResponse.Field;
import com.careerform.formanalysis.api.dto.response.GenericFieldsResponse.Reason;
import com.careerform.formanalysis.application.correction.GenericCorrectionPipeline.Inferences;
import com.careerform.formanalysis.domain.GenericFieldPolicy;
import com.careerform.formanalysis.domain.GenericFieldPolicy.Assessment;
import com.careerform.formanalysis.infrastructure.llm.ChoiceFieldResolver.Mapping;

/** 보정을 마친 답에 입력 판정을 붙여 요청의 칸 순서대로 응답 칸을 만든다. */
@RequiredArgsConstructor
public final class GenericFieldMapper {

    private final GenericFieldPolicy fieldPolicy;

    public List<Field> inRequestOrder(
        GenericFieldsRequest request,
        Map<String, Mapping> mappings,
        Inferences inferences
    ) {
        return request.fieldCandidatesInTraversalOrder().stream()
            .map(candidate -> toField(request, candidate, mappings.get(candidate.candidateId()), inferences))
            .toList();
    }

    private Field toField(
        GenericFieldsRequest request,
        FieldCandidate candidate,
        Mapping answered,
        Inferences inferences
    ) {
        Mapping mapping = answered != null ? answered : new Mapping(null, 0.0, false, Reason.LLM_UNAVAILABLE);
        Assessment assessment = fieldPolicy.assess(
            candidate, mapping.profileFieldKey(), mapping.binding(), request.supportedWriteCommands());
        return new Field(candidate.candidateId(), mapping.profileFieldKey(), mapping.confidence(),
            mapping.categoryConfirmed(), mapping.reason(), assessment.autofillPolicy(),
            assessment.interactionStatus(), assessment.writePlan(), mapping.binding(),
            inferences.of(candidate.candidateId()));
    }
}
