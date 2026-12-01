package com.careerform.formanalysis.application.validator;

import static com.careerform.formanalysis.application.validator.FieldsRequestValidator.SCHEMA_VERSION;
import static java.util.stream.Collectors.toSet;

import java.util.HashSet;
import java.util.Set;

import org.springframework.util.StringUtils;

import com.careerform.formanalysis.application.port.FieldMappingResolver.Match;
import com.careerform.formanalysis.application.port.FieldMappingResolver.Resolution;
import com.careerform.formanalysis.application.port.FieldMappingResolver.Result;
import com.careerform.formanalysis.domain.SupportedProfileFields;
import com.careerform.formanalysis.api.dto.request.FieldsAnalysisRequest;
import com.careerform.formanalysis.api.dto.request.FieldsAnalysisRequest.FieldCandidate;
import com.careerform.formanalysis.application.exception.ResolverException;

/** 필드 분석 답이 후보마다 하나씩이고, 지원하는 프로필 항목만 가리키는지 검사한다. */
public final class FieldsResolutionValidator {

    private static final String INVALID_RESOLUTION_MESSAGE = "Resolver 출력 계약을 확인할 수 없습니다";

    private FieldsResolutionValidator() {
    }

    public static void validate(
        FieldsAnalysisRequest request,
        Resolution resolution,
        SupportedProfileFields supportedProfileFields
    ) {
        validateHeader(request, resolution);
        Set<String> candidateIds = request.fieldCandidatesInTraversalOrder().stream()
            .map(FieldCandidate::candidateId)
            .collect(toSet());
        Set<String> answeredIds = new HashSet<>();
        for (Result result : resolution.results()) {
            require(result != null);
            require(StringUtils.hasText(result.candidateId()));
            require(answeredIds.add(result.candidateId()));
            require(candidateIds.contains(result.candidateId()));
            validateProfileField(result, supportedProfileFields);
        }
        require(answeredIds.equals(candidateIds));
    }

    private static void validateHeader(FieldsAnalysisRequest request, Resolution resolution) {
        require(resolution != null);
        require(resolution.schemaVersion() == SCHEMA_VERSION);
        require(request.snapshotId().equals(resolution.snapshotId()));
        require(resolution.results() != null);
    }

    private static void validateProfileField(Result result, SupportedProfileFields supportedProfileFields) {
        if (!(result instanceof Match match) || match.valueBinding() == null) {
            return;
        }
        String profileFieldKey = match.valueBinding().profileFieldKey();
        require(profileFieldKey == null || supportedProfileFields.contains(profileFieldKey));
    }

    private static void require(boolean condition) {
        if (!condition) {
            throw new ResolverException(INVALID_RESOLUTION_MESSAGE);
        }
    }
}
