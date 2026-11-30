package com.careerform.formanalysis.application;

import static com.careerform.formanalysis.application.InteractionCandidatePolicy.eligible;
import static com.careerform.formanalysis.application.InteractionCandidatePolicy.isCalendarRole;
import static com.careerform.formanalysis.application.InteractionCandidatePolicy.isSelectOption;
import static com.careerform.formanalysis.application.InteractionCandidatePolicy.isStructureActionRole;
import static com.careerform.formanalysis.application.InteractionCandidatePolicy.validCalendarCandidate;
import static com.careerform.formanalysis.application.InteractionCandidatePolicy.validStructure;
import static com.careerform.formanalysis.application.InteractionCandidatePolicy.validStructureAction;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.application.FormAnalysisRouter.GenericRouteKind;
import com.careerform.formanalysis.application.InteractionObservationProjector.Projection;
import com.careerform.formanalysis.application.port.InteractionDecisionProvider;
import com.careerform.formanalysis.application.port.InteractionDecisionProvider.Abstained;
import com.careerform.formanalysis.application.port.InteractionDecisionProvider.Batch;
import com.careerform.formanalysis.application.port.InteractionDecisionProvider.Resolution;
import com.careerform.formanalysis.application.port.InteractionDecisionProvider.Result;
import com.careerform.formanalysis.application.port.InteractionDecisionProvider.Selected;
import com.careerform.formanalysis.dto.InteractionDecisionRequest;
import com.careerform.formanalysis.dto.InteractionDecisionRequest.Candidate;
import com.careerform.formanalysis.dto.InteractionDecisionRequest.Control;
import com.careerform.formanalysis.dto.InteractionDecisionRequest.Decision;
import com.careerform.formanalysis.dto.InteractionDecisionRequest.Element;
import com.careerform.formanalysis.dto.InteractionDecisionRequest.Role;
import com.careerform.formanalysis.dto.InteractionDecisionResponse;
import com.careerform.formanalysis.exception.InvalidSnapshotException;
import com.careerform.formanalysis.exception.ResolverException;
import com.careerform.formanalysis.infrastructure.AnalysisProviderSelection;

@Service
@RequiredArgsConstructor
public final class InteractionDecisionService {

    private static final int SCHEMA_VERSION = 2;
    private static final int MAX_DECISIONS = 8;
    private static final int MAX_CANDIDATES_PER_DECISION = 24;
    private static final int MAX_CALENDAR_CANDIDATES_PER_DECISION = 8;
    private static final int MAX_TOTAL_CANDIDATES = 96;
    private static final int MAX_TOTAL_CALENDAR_CANDIDATES = 32;
    private static final Set<String> CANONICAL_FIELDS = new SupportedProfileFields().keys();
    private static final String INVALID_SNAPSHOT_MESSAGE = "동적 관찰 snapshot 관계를 확인할 수 없습니다";
    private static final String INVALID_RESOLUTION_MESSAGE = "동적 판단 출력 계약을 확인할 수 없습니다";

    private final Optional<InteractionDecisionProvider> provider;
    private final FormAnalysisRouter router;
    private final InteractionObservationProjector projector;
    private final AnalysisProviderSelection selection;

    /**
     * 화면에서 관찰한 후보 요소 중 각 역할에 맞는 것을 AI로 고른다.
     * 저장된 회사 정책이 있거나 정책을 확인할 수 없는 사이트는 AI를 호출하지 않는다.
     *
     * @param request snapshot. 사이트 정보와 문제(역할, 후보 요소) 목록을 담는다
     * @return 문제별 선택 또는 보류 결과. AI를 호출하지 않았거나 판단에 실패하면 그 사유를 담은 상태
     * @throws InvalidSnapshotException 요청의 문제와 후보 관계가 올바르지 않은 경우
     */
    public InteractionDecisionResponse decide(InteractionDecisionRequest request) {
        validateSnapshot(request);
        GenericRouteKind route = router.routeGeneric(
            request.site().host(),
            request.site().pathPattern()
        );
        if (route == GenericRouteKind.STATIC_POLICY_PRESENT) {
            return InteractionDecisionResponse.staticPolicyPresent(
                request.snapshotId()
            );
        }
        if (route == GenericRouteKind.POLICY_UNAVAILABLE) {
            return InteractionDecisionResponse.policyUnavailable(
                request.snapshotId()
            );
        }
        if (!selection.enabled() || provider.isEmpty()) {
            return InteractionDecisionResponse.llmUnavailable(
                request.snapshotId()
            );
        }

        try {
            Projection projection = projector.project(request);
            Resolution providerResolution = provider.orElseThrow().decide(projection.batch());
            validateProjectedResolution(projection.batch(), providerResolution);
            Resolution resolution = projection.restore(providerResolution);
            validateResolution(request, resolution);
            return InteractionDecisionResponse.complete(
                request.snapshotId(),
                responseDecisions(request, resolution)
            );
        }
        catch (ResolverException exception) {
            return InteractionDecisionResponse.llmUnavailable(
                request.snapshotId()
            );
        }
    }

    private static void validateProjectedResolution(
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
                || isBlank(result.decisionId())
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

    private static void validateSnapshot(InteractionDecisionRequest request) {
        if (request == null
            || request.schemaVersion() != SCHEMA_VERSION
            || request.site() == null
            || isBlank(request.snapshotId())
            || request.decisions() == null
            || request.decisions().isEmpty()
            || request.decisions().size() > MAX_DECISIONS) {
            invalidSnapshot();
        }
        Set<String> decisionIds = new HashSet<>();
        Set<String> candidateIds = new HashSet<>();
        int candidateCount = 0;
        int calendarCandidateCount = 0;
        for (Decision decision : request.decisions()) {
            if (decision == null
                || isBlank(decision.decisionId())
                || !isOpaqueId(decision.decisionId())
                || !decisionIds.add(decision.decisionId())
                || decision.role() == null
                || isBlank(decision.canonicalFieldKey())
                || !CANONICAL_FIELDS.contains(decision.canonicalFieldKey())
                || decision.candidates() == null
                || decision.candidates().isEmpty()
                || decision.candidates().size() > MAX_CANDIDATES_PER_DECISION
                || isCalendarRole(decision.role())
                    && decision.candidates().size() > MAX_CALENDAR_CANDIDATES_PER_DECISION
                || (decision.role() == Role.ROW_KIND_OPTION) != (decision.targetKind() != null)) {
                invalidSnapshot();
            }
            for (Candidate candidate : decision.candidates()) {
                if (candidate == null
                    || isBlank(candidate.candidateId())
                    || !isOpaqueId(candidate.candidateId())
                    || !candidateIds.add(candidate.candidateId())
                    || candidate.element() == null
                    || candidate.control() == null
                    || candidate.visibility() == null
                    || candidate.relationToTarget() == null) {
                    invalidSnapshot();
                }
                candidateCount++;
                boolean resultRole = decision.role().name().startsWith("SEARCH_RESULT_");
                boolean calendarRole = isCalendarRole(decision.role());
                if (resultRole
                    && (candidate.semanticContext() != null || !validStructure(candidate.structure()))) {
                    invalidSnapshot();
                }
                if (calendarRole) {
                    calendarCandidateCount++;
                    if (candidate.semanticContext() != null || candidate.structure() != null
                        || !validCalendarCandidate(decision.role(), candidate)) {
                        invalidSnapshot();
                    }
                }
                else if (candidate.calendarStructure() != null) {
                    invalidSnapshot();
                }
                if (isStructureActionRole(decision.role()) && !validStructureAction(candidate)
                    || decision.role() == Role.ROW_KIND_OPTION && !isSelectOption(candidate)
                    || decision.role() != Role.ROW_KIND_OPTION
                        && (candidate.element() == Element.SELECT || candidate.control() == Control.OPTION)) {
                    invalidSnapshot();
                }
            }
        }
        if (candidateCount > MAX_TOTAL_CANDIDATES
            || calendarCandidateCount > MAX_TOTAL_CALENDAR_CANDIDATES) {
            invalidSnapshot();
        }
    }

    private static void validateResolution(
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
                || isBlank(result.decisionId())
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
        if (isBlank(candidateId)) {
            return null;
        }
        return decision.candidates().stream()
            .filter(candidate -> candidate.candidateId().equals(candidateId))
            .findFirst()
            .orElse(null);
    }

    private static List<InteractionDecisionResponse.Decision> responseDecisions(
        InteractionDecisionRequest request,
        Resolution resolution
    ) {
        Map<String, Result> byId = new HashMap<>();
        for (Result result : resolution.results()) {
            byId.put(result.decisionId(), result);
        }
        return request.decisions().stream().map(decision -> {
            Result result = byId.get(
                decision.decisionId()
            );
            if (result instanceof Selected selected) {
                return InteractionDecisionResponse.Decision.selected(
                    decision.decisionId(),
                    decision.role(),
                    selected.candidateId()
                );
            }
            return InteractionDecisionResponse.Decision.abstained(
                decision.decisionId(),
                decision.role()
            );
        }).toList();
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static boolean isOpaqueId(String value) {
        return value != null
            && value.matches("[A-Za-z][A-Za-z0-9_-]{0,63}");
    }

    private static void invalidSnapshot() {
        throw new InvalidSnapshotException(INVALID_SNAPSHOT_MESSAGE);
    }

    private static void invalidResolution() {
        throw new ResolverException(INVALID_RESOLUTION_MESSAGE);
    }
}
