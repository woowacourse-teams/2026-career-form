package com.careerform.formanalysis.adapter.preparation.application.validator;

import static com.careerform.formanalysis.adapter.preparation.application.validator.PreparationRequestValidator.SCHEMA_VERSION;
import static java.util.function.Function.identity;
import static java.util.stream.Collectors.toMap;
import static java.util.stream.Collectors.toSet;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.springframework.util.StringUtils;

import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest.ActionCandidate;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest.Section;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest;
import com.careerform.formanalysis.adapter.preparation.application.resolver.PreparationResolver.NoAction;
import com.careerform.formanalysis.adapter.preparation.application.resolver.PreparationResolver.Resolution;
import com.careerform.formanalysis.adapter.preparation.application.resolver.PreparationResolver.Result;
import com.careerform.formanalysis.adapter.preparation.application.resolver.PreparationResolver.RevealAction;
import com.careerform.formanalysis.adapter.preparation.application.resolver.PreparationResolver.SelectOptionAction;
import com.careerform.formanalysis.common.exception.AnalysisFailedException;

/** 준비 분석 답이 후보마다 하나씩이고, 그 동작을 실제로 할 수 있는지 검사한다. */
public final class PreparationResolutionValidator {

    private static final String INVALID_RESOLUTION_MESSAGE = "Resolver 출력 계약을 확인할 수 없습니다";

    private PreparationResolutionValidator() {
    }

    public static void validate(PreparationAnalysisRequest request, Resolution resolution) {
        validateHeader(request, resolution);
        Map<String, ActionCandidate> candidates = request.actionCandidatesInTraversalOrder().stream()
            .collect(toMap(ActionCandidate::candidateId, identity()));
        Set<String> sectionIds = request.sections().stream().map(Section::sectionId).collect(toSet());
        Set<String> answeredIds = new HashSet<>();
        for (Result result : resolution.results()) {
            require(result != null);
            require(StringUtils.hasText(result.candidateId()));
            require(answeredIds.add(result.candidateId()));
            require(candidates.containsKey(result.candidateId()));
            validateAction(result, candidates.get(result.candidateId()), sectionIds);
        }
        require(answeredIds.equals(candidates.keySet()));
    }

    private static void validateHeader(PreparationAnalysisRequest request, Resolution resolution) {
        require(resolution != null);
        require(resolution.schemaVersion() == SCHEMA_VERSION);
        require(request.snapshotId().equals(resolution.snapshotId()));
        require(resolution.results() != null);
    }

    private static void validateAction(Result result, ActionCandidate candidate, Set<String> sectionIds) {
        if (result instanceof NoAction) {
            return;
        }
        require(candidate.operable());
        if (result instanceof RevealAction reveal) {
            requireSection(reveal.targetSectionId(), sectionIds);
        }
        if (result instanceof SelectOptionAction select) {
            require(StringUtils.hasText(select.profileFieldKey()));
            requireSection(select.targetSectionId(), sectionIds);
        }
    }

    private static void requireSection(String sectionId, Set<String> sectionIds) {
        require(StringUtils.hasText(sectionId));
        require(sectionIds.contains(sectionId));
    }

    private static void require(boolean condition) {
        if (!condition) {
            throw new AnalysisFailedException(INVALID_RESOLUTION_MESSAGE);
        }
    }
}
