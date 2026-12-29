package com.careerform.formanalysis.generic.field.application.mapper;

import java.util.List;
import java.util.Map;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.common.domain.decision.WriteCommand;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.FieldCandidate;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.generic.field.api.dto.response.GenericFieldsResponse.Field;
import com.careerform.formanalysis.generic.field.api.dto.response.GenericFieldsResponse.WritePlan;
import com.careerform.formanalysis.generic.field.domain.FieldMapping;
import com.careerform.formanalysis.generic.field.domain.GenericFieldPolicy.Assessment;
import com.careerform.formanalysis.generic.field.domain.GenericFieldPolicy;
import com.careerform.formanalysis.generic.field.domain.decision.Reason;
import com.careerform.formanalysis.generic.field.domain.rule.CorrectionPipeline.Inferences;

/** 보정을 마친 답에 입력 판정을 붙여 요청의 칸 순서대로 응답 칸을 만든다. */
@RequiredArgsConstructor
public final class GenericFieldsMapper {

    private final GenericFieldPolicy fieldPolicy;

    public List<Field> inRequestOrder(
        GenericFieldsRequest request,
        Map<String, FieldMapping> mappings,
        Inferences inferences
    ) {
        return request.fieldCandidatesInTraversalOrder().stream()
            .map(candidate -> toField(request, candidate, mappings.get(candidate.candidateId()), inferences))
            .toList();
    }

    private Field toField(
        GenericFieldsRequest request,
        FieldCandidate candidate,
        FieldMapping answered,
        Inferences inferences
    ) {
        FieldMapping mapping = answered != null ? answered : new FieldMapping(null, 0.0, false, Reason.LLM_UNAVAILABLE);
        Assessment assessment = fieldPolicy.assess(
            candidate, mapping.profileFieldKey(), mapping.binding(), request.supportedWriteCommands());
        return new Field(candidate.candidateId(), mapping.profileFieldKey(), mapping.confidence(),
            mapping.categoryConfirmed(), mapping.reason(), assessment.autofillPolicy(),
            assessment.interactionStatus(), writePlan(assessment.writeCommand()), mapping.binding(),
            inferences.of(candidate.candidateId()));
    }

    private static WritePlan writePlan(WriteCommand command) {
        return command == null ? null : WritePlan.from(command);
    }
}
