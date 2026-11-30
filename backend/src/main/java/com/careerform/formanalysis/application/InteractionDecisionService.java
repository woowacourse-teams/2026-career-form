package com.careerform.formanalysis.application;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.careerform.formanalysis.application.FormAnalysisRouter.GenericRouteKind;
import com.careerform.formanalysis.application.InteractionObservationProjector.Projection;
import com.careerform.formanalysis.application.port.InteractionDecisionProvider;
import com.careerform.formanalysis.application.port.InteractionDecisionProvider.Abstained;
import com.careerform.formanalysis.application.port.InteractionDecisionProvider.Batch;
import com.careerform.formanalysis.application.port.InteractionDecisionProvider.Resolution;
import com.careerform.formanalysis.application.port.InteractionDecisionProvider.Result;
import com.careerform.formanalysis.application.port.InteractionDecisionProvider.Selected;
import com.careerform.formanalysis.dto.InteractionDecisionRequest;
import com.careerform.formanalysis.dto.InteractionDecisionRequest.CalendarStructure;
import com.careerform.formanalysis.dto.InteractionDecisionRequest.Candidate;
import com.careerform.formanalysis.dto.InteractionDecisionRequest.Control;
import com.careerform.formanalysis.dto.InteractionDecisionRequest.Decision;
import com.careerform.formanalysis.dto.InteractionDecisionRequest.Element;
import com.careerform.formanalysis.dto.InteractionDecisionRequest.RelationToTarget;
import com.careerform.formanalysis.dto.InteractionDecisionRequest.ResultStructure;
import com.careerform.formanalysis.dto.InteractionDecisionRequest.Role;
import com.careerform.formanalysis.dto.InteractionDecisionRequest.Visibility;
import com.careerform.formanalysis.dto.InteractionDecisionResponse;
import com.careerform.formanalysis.exception.InvalidSnapshotException;
import com.careerform.formanalysis.exception.ResolverException;
import com.careerform.formanalysis.infrastructure.AnalysisProviderSelection;

@Service
public final class InteractionDecisionService {

    private static final int SCHEMA_VERSION = 2;
    private static final int MAX_DECISIONS = 8;
    private static final int MAX_CANDIDATES_PER_DECISION = 24;
    private static final int MAX_CALENDAR_CANDIDATES_PER_DECISION = 8;
    private static final int MAX_TOTAL_CANDIDATES = 96;
    private static final int MAX_TOTAL_CALENDAR_CANDIDATES = 32;
    private static final Set<String> CANONICAL_FIELDS = new SupportedProfileFields().keys();
    private static final String INVALID_SNAPSHOT_MESSAGE =
        "동적 관찰 snapshot 관계를 확인할 수 없습니다";
    private static final String INVALID_RESOLUTION_MESSAGE =
        "동적 판단 출력 계약을 확인할 수 없습니다";

    private final Optional<InteractionDecisionProvider> provider;
    private final FormAnalysisRouter router;
    private final InteractionObservationProjector projector;
    private final boolean analysisEnabled;

    public InteractionDecisionService(
        Optional<InteractionDecisionProvider> provider,
        FormAnalysisRouter router,
        InteractionObservationProjector projector
    ) {
        this(provider, router, projector, new AnalysisProviderSelection(true, "openai"));
    }

    @Autowired
    public InteractionDecisionService(
        Optional<InteractionDecisionProvider> provider,
        FormAnalysisRouter router,
        InteractionObservationProjector projector,
        AnalysisProviderSelection selection
    ) {
        this.provider = provider;
        this.router = router;
        this.projector = projector;
        this.analysisEnabled = selection.enabled();
    }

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
        if (!analysisEnabled || provider.isEmpty()) {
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

    private static boolean eligible(Role role, Candidate candidate) {
        if (candidate.visibility() != Visibility.VISIBLE
            || Boolean.TRUE.equals(candidate.disabled())
            || Boolean.TRUE.equals(candidate.inert())) {
            return false;
        }
        return switch (role) {
            case SEARCH_RESULT_CONTAINER, SEARCH_RESULT_ITEM, SEARCH_RESULT_ACTION ->
                !Boolean.TRUE.equals(candidate.readonly())
                    && validStructure(candidate.structure())
                    && candidate.semanticContext() == null
                    && (candidate.relationToTarget() == RelationToTarget.DIALOG_CONTROL
                        || candidate.relationToTarget() == RelationToTarget.SAME_CONTAINER)
                    && (role == Role.SEARCH_RESULT_CONTAINER ? candidate.control() == Control.CONTAINER
                        : role == Role.SEARCH_RESULT_ITEM ? candidate.control() == Control.ITEM
                        : candidate.control() == Control.BUTTON && !candidate.structure().activation().equals("none"));
            case SEARCH_POPUP_OPENER -> !Boolean.TRUE.equals(candidate.readonly())
                && (candidate.element() == Element.BUTTON
                    || candidate.element() == Element.LINK
                    || candidate.element() == Element.INPUT)
                && candidate.control() == Control.BUTTON
                && (candidate.relationToTarget()
                    == RelationToTarget.SAME_FIELD_GROUP
                    || candidate.relationToTarget()
                        == RelationToTarget.SAME_REPEAT_ROW);
            case SEARCH_QUERY_INPUT -> !Boolean.TRUE.equals(candidate.readonly())
                && candidate.element() == Element.INPUT
                && (candidate.control() == Control.TEXT
                    || candidate.control() == Control.SEARCH)
                && (candidate.relationToTarget()
                    == RelationToTarget.DIALOG_CONTROL
                    || candidate.relationToTarget()
                        == RelationToTarget.SAME_CONTAINER);
            case SEARCH_SUBMIT -> !Boolean.TRUE.equals(candidate.readonly())
                && (candidate.element() == Element.BUTTON
                    || candidate.element() == Element.INPUT
                    || candidate.element() == Element.LINK)
                && (candidate.control() == Control.BUTTON
                    || candidate.control() == Control.SUBMIT)
                && (candidate.relationToTarget()
                    == RelationToTarget.DIALOG_CONTROL
                    || candidate.relationToTarget()
                        == RelationToTarget.SAME_CONTAINER);
            case CALENDAR_OPENER, CALENDAR_YEAR_TRIGGER, CALENDAR_YEAR_CONTROL,
                CALENDAR_MONTH_CONTROL, CALENDAR_DAY_CONTROL, CALENDAR_NAVIGATION, CALENDAR_APPLY ->
                    eligibleCalendar(role, candidate);
            case REPEAT_ADD, SECTION_REVEAL -> validStructureAction(candidate);
            case ROW_KIND_OPTION -> !Boolean.TRUE.equals(candidate.readonly()) && isSelectOption(candidate);
        };
    }

    private static boolean eligibleCalendar(Role role, Candidate candidate) {
        if (Boolean.TRUE.equals(candidate.readonly()) || !validCalendarCandidate(role, candidate)) return false;
        if (role == Role.CALENDAR_OPENER) {
            return "bound-target".equals(candidate.calendarStructure().ownership())
                ? candidate.relationToTarget() == RelationToTarget.TARGET_CONTROL
                : candidate.relationToTarget() == RelationToTarget.SAME_FIELD_GROUP;
        }
        return candidate.relationToTarget() == RelationToTarget.DIALOG_CONTROL
            || candidate.relationToTarget() == RelationToTarget.SAME_CONTAINER;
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

    private static boolean isStructureActionRole(Role role) {
        return role == Role.REPEAT_ADD || role == Role.SECTION_REVEAL;
    }

    private static boolean validStructureAction(Candidate candidate) {
        return candidate.visibility() == Visibility.VISIBLE
            && !Boolean.TRUE.equals(candidate.disabled())
            && !Boolean.TRUE.equals(candidate.readonly())
            && !Boolean.TRUE.equals(candidate.inert())
            && candidate.element() != Element.SELECT
            && candidate.control() == Control.BUTTON;
    }

    private static boolean isSelectOption(Candidate candidate) {
        return candidate.element() == Element.SELECT && candidate.control() == Control.OPTION;
    }

    private static boolean isCalendarRole(Role role) {
        return role.name().startsWith("CALENDAR_");
    }

    private static boolean validStructure(ResultStructure structure) {
        return structure != null && structure.tag() != null
            && structure.tag().matches("div|li|span|ul|ol|table|tbody|tr|td|button|a|input")
            && structure.ariaRole() != null && structure.ariaRole().matches("none|list|listbox|row|listitem|option|button")
            && structure.activation() != null && structure.activation().matches("none|native|inline-click|keyboard")
            && structure.depth() >= 0 && structure.depth() <= 6
            && structure.childCount() >= 0 && structure.childCount() <= 24;
    }

    private static boolean validCalendarStructure(CalendarStructure structure) {
        return structure != null
            && structure.tag() != null && structure.tag().matches("input|img|button|select|table|a|div")
            && structure.activation() != null && structure.activation().matches("click|focus|change|none")
            && structure.ownership() != null
            && structure.ownership().matches("linked-popup|single-field|adjacent-trigger|bound-target")
            && structure.unit() != null && structure.unit().matches("month|day")
            && structure.unitEvidence() != null
            && structure.unitEvidence().matches("target-format|target-label|month-options")
            && (!structure.unitEvidence().equals("month-options") || structure.unit().equals("month"))
            && structure.valueShape() != null
            && structure.valueShape().matches("none|year-options|month-options|day-grid|previous|next|apply");
    }

    private static boolean validCalendarCandidate(Role role, Candidate candidate) {
        CalendarStructure structure = candidate.calendarStructure();
        if (!validCalendarStructure(structure)) return false;
        return switch (role) {
            case CALENDAR_OPENER -> structure.valueShape().equals("none")
                && (structure.activation().equals("click") || structure.tag().equals("input")
                    && structure.activation().equals("focus") && structure.ownership().equals("bound-target"));
            case CALENDAR_YEAR_TRIGGER -> structure.activation().equals("click")
                && structure.valueShape().equals("none");
            case CALENDAR_YEAR_CONTROL -> structure.tag().equals("select")
                && structure.activation().equals("change") && structure.valueShape().equals("year-options");
            case CALENDAR_MONTH_CONTROL -> structure.tag().equals("select")
                && structure.activation().equals("change") && structure.valueShape().equals("month-options");
            case CALENDAR_DAY_CONTROL -> structure.unit().equals("day") && structure.activation().equals("click")
                && structure.valueShape().equals("day-grid");
            case CALENDAR_NAVIGATION -> structure.activation().equals("click")
                && (structure.valueShape().equals("previous") || structure.valueShape().equals("next"));
            case CALENDAR_APPLY -> structure.activation().equals("click") && structure.valueShape().equals("apply");
            default -> false;
        };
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
