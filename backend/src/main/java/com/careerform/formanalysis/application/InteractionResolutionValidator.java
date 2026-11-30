package com.careerform.formanalysis.application;

import static com.careerform.formanalysis.application.InteractionCandidatePolicy.eligible;
import static com.careerform.formanalysis.application.InteractionRequestValidator.SCHEMA_VERSION;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import org.springframework.util.StringUtils;

import com.careerform.formanalysis.application.port.InteractionDecisionProvider;
import com.careerform.formanalysis.application.port.InteractionDecisionProvider.Abstained;
import com.careerform.formanalysis.application.port.InteractionDecisionProvider.Batch;
import com.careerform.formanalysis.application.port.InteractionDecisionProvider.Resolution;
import com.careerform.formanalysis.application.port.InteractionDecisionProvider.Result;
import com.careerform.formanalysis.application.port.InteractionDecisionProvider.Selected;
import com.careerform.formanalysis.dto.InteractionDecisionRequest;
import com.careerform.formanalysis.dto.InteractionDecisionRequest.Candidate;
import com.careerform.formanalysis.dto.InteractionDecisionRequest.Decision;
import com.careerform.formanalysis.exception.ResolverException;

/** AI의 답이 보낸 문제와 후보에 맞는지, 고른 요소를 그 역할에 써도 되는지 검사한다. */
final class InteractionResolutionValidator {

    private static final String INVALID_RESOLUTION_MESSAGE = "동적 판단 출력 계약을 확인할 수 없습니다";

    private InteractionResolutionValidator() {
    }

    static void validateProjected(
        Batch batch,
        Resolution resolution
    ) {
        if (resolution == null
            || resolution.schemaVersion() != SCHEMA_VERSION
            || resolution.results() == null) {
            invalidResolution();
        }
        Map<String, InteractionDecisionProvider.Decision> decisions =
            new LinkedHashMap<>();
        for (InteractionDecisionProvider.Decision decision : batch.decisions()) {
            decisions.put(decision.decisionId(), decision);
        }
        Set<String> resultIds = new HashSet<>();
        for (Result result : resolution.results()) {
            if (result == null
                || !StringUtils.hasText(result.decisionId())
                || !resultIds.add(result.decisionId())) {
                invalidResolution();
            }
            InteractionDecisionProvider.Decision decision = decisions.get(
                result.decisionId()
            );
            if (decision == null || decision.role() != result.role()) {
                invalidResolution();
            }
            if (result instanceof Selected selected) {
                boolean candidateExists = decision.candidates().stream().anyMatch(
                    candidate -> candidate.candidateId().equals(
                        selected.candidateId()
                    )
                );
                if (!candidateExists) {
                    invalidResolution();
                }
            }
            else if (!(result instanceof Abstained)) {
                invalidResolution();
            }
        }
        if (!resultIds.equals(decisions.keySet())) {
            invalidResolution();
        }
    }

    static void validate(
        InteractionDecisionRequest request,
        Resolution resolution
    ) {
        if (resolution == null
            || resolution.schemaVersion() != SCHEMA_VERSION
            || resolution.results() == null) {
            invalidResolution();
        }

        Map<String, Decision> decisions = new LinkedHashMap<>();
        for (Decision decision : request.decisions()) {
            decisions.put(decision.decisionId(), decision);
        }
        Set<String> resultIds = new HashSet<>();
        for (Result result : resolution.results()) {
            if (result == null
                || !StringUtils.hasText(result.decisionId())
                || !resultIds.add(result.decisionId())) {
                invalidResolution();
            }
            Decision decision = decisions.get(result.decisionId());
            if (decision == null || decision.role() != result.role()) {
                invalidResolution();
            }
            if (result instanceof Selected selected) {
                Candidate candidate = candidate(decision, selected.candidateId());
                if (candidate == null || !eligible(decision.role(), candidate)) {
                    invalidResolution();
                }
            }
            else if (!(result instanceof Abstained)) {
                invalidResolution();
            }
        }
        if (!resultIds.equals(decisions.keySet())) {
            invalidResolution();
        }
    }

    private static Candidate candidate(Decision decision, String candidateId) {
        if (!StringUtils.hasText(candidateId)) {
            return null;
        }
        return decision.candidates().stream()
            .filter(candidate -> candidate.candidateId().equals(candidateId))
            .findFirst()
            .orElse(null);
    }

    private static void invalidResolution() {
        throw new ResolverException(INVALID_RESOLUTION_MESSAGE);
    }
}
