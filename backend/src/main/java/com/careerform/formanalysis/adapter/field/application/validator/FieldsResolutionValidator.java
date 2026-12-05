package com.careerform.formanalysis.adapter.field.application.validator;

import static com.careerform.formanalysis.adapter.field.application.validator.FieldsRequestValidator.SCHEMA_VERSION;
import static java.util.stream.Collectors.toSet;

import java.util.HashSet;
import java.util.Set;

import org.springframework.util.StringUtils;

import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.FieldCandidate;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest;
import com.careerform.formanalysis.adapter.field.application.resolver.FieldMappingResolver.Resolution;
import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.common.domain.match.Result;
import com.careerform.formanalysis.common.exception.AnalysisFailedException;

/** 필드 분석 답이 후보마다 하나씩이고, 지원하는 프로필 항목만 가리키는지 검사한다. */
public final class FieldsResolutionValidator {

    private static final String INVALID_RESOLUTION_MESSAGE = "Resolver 출력 계약을 확인할 수 없습니다";

    private FieldsResolutionValidator() {
    }

    public static void validate(
        FieldsAnalysisRequest request,
        Resolution resolution,
        ProfileFields profileFields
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
            validateProfileField(result, profileFields);
        }
        require(answeredIds.equals(candidateIds));
    }

    private static void validateHeader(FieldsAnalysisRequest request, Resolution resolution) {
        require(resolution != null);
        require(resolution.schemaVersion() == SCHEMA_VERSION);
        require(request.snapshotId().equals(resolution.snapshotId()));
        require(resolution.results() != null);
    }

    private static void validateProfileField(Result result, ProfileFields profileFields) {
        if (result.matchedBinding().isEmpty()) {
            return;
        }
        String profileFieldKey = result.matchedBinding().get().profileFieldKey();
        require(profileFieldKey == null || profileFields.contains(profileFieldKey));
    }

    private static void require(boolean condition) {
        if (!condition) {
            throw new AnalysisFailedException(INVALID_RESOLUTION_MESSAGE);
        }
    }
}
