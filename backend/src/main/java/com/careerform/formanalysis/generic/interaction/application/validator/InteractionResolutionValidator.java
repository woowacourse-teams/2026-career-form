package com.careerform.formanalysis.generic.interaction.application.validator;

import static com.careerform.formanalysis.generic.interaction.domain.InteractionCandidateRules.eligible;
import static com.careerform.formanalysis.generic.interaction.application.validator.InteractionRequestValidator.SCHEMA_VERSION;
import static java.util.function.Function.identity;
import static java.util.stream.Collectors.toMap;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Stream;

import org.springframework.util.StringUtils;

import com.careerform.formanalysis.common.exception.AnalysisFailedException;
import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest.Decision;
import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest.Role;
import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest;
import com.careerform.formanalysis.generic.interaction.application.port.InteractionAnalyzer.Batch;
import com.careerform.formanalysis.generic.interaction.application.port.InteractionAnalyzer.Resolution;
import com.careerform.formanalysis.generic.interaction.application.port.InteractionAnalyzer.Result;
import com.careerform.formanalysis.generic.interaction.application.port.InteractionAnalyzer.Selected;
import com.careerform.formanalysis.generic.interaction.application.port.InteractionAnalyzer;

/** AI의 답이 보낸 문제와 후보에 맞는지, 고른 요소를 그 역할에 써도 되는지 검사한다. */
public final class InteractionResolutionValidator {

    private static final String INVALID_RESOLUTION_MESSAGE = "동적 판단 출력 계약을 확인할 수 없습니다";

    private InteractionResolutionValidator() {
    }

    /** AI의 답이 보낸 별명 목록 안에서 문제마다 하나씩 나왔는지 본다. */
    public static void validateProjected(Batch batch, Resolution resolution) {
        Map<String, InteractionAnalyzer.Decision> decisions = batch.decisions().stream()
            .collect(toMap(InteractionAnalyzer.Decision::decisionId, identity()));
        validateAnswers(resolution, decisions.keySet(), result -> decisions.get(result.decisionId()).role());
        selections(resolution).forEach(selected -> require(
            decisions.get(selected.decisionId()).offers(selected.candidateId())));
    }

    /** 원래 ID로 되돌린 답에 더해, 고른 요소를 그 역할에 써도 되는지 본다. */
    public static void validate(InteractionDecisionRequest request, Resolution resolution) {
        Map<String, Decision> decisions = request.decisions().stream()
            .collect(toMap(Decision::decisionId, identity()));
        validateAnswers(resolution, decisions.keySet(), result -> decisions.get(result.decisionId()).role());
        selections(resolution).forEach(selected -> require(
            usableFor(decisions.get(selected.decisionId()), selected.candidateId())));
    }

    /** 문제마다 답이 정확히 하나이고 역할이 같아야 한다. */
    private static void validateAnswers(
        Resolution resolution,
        Set<String> decisionIds,
        Function<Result, Role> askedRole
    ) {
        require(resolution != null);
        require(resolution.schemaVersion() == SCHEMA_VERSION);
        require(resolution.results() != null);
        Set<String> answeredIds = new HashSet<>();
        for (Result result : resolution.results()) {
            require(result != null);
            require(StringUtils.hasText(result.decisionId()));
            require(answeredIds.add(result.decisionId()));
            require(decisionIds.contains(result.decisionId()));
            require(askedRole.apply(result) == result.role());
        }
        require(answeredIds.equals(decisionIds));
    }

    private static Stream<Selected> selections(Resolution resolution) {
        return resolution.results().stream()
            .filter(Selected.class::isInstance)
            .map(Selected.class::cast);
    }

    private static boolean usableFor(Decision decision, String candidateId) {
        return decision.candidate(candidateId)
            .filter(candidate -> eligible(decision.role(), candidate))
            .isPresent();
    }

    private static void require(boolean condition) {
        if (!condition) {
            throw new AnalysisFailedException(INVALID_RESOLUTION_MESSAGE);
        }
    }
}
