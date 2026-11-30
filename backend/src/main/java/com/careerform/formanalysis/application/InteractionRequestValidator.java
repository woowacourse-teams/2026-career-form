package com.careerform.formanalysis.application;

import static com.careerform.formanalysis.application.InteractionCandidatePolicy.isCalendarRole;
import static com.careerform.formanalysis.application.InteractionCandidatePolicy.isSelectOption;
import static com.careerform.formanalysis.application.InteractionCandidatePolicy.isStructureActionRole;
import static com.careerform.formanalysis.application.InteractionCandidatePolicy.validCalendarCandidate;
import static com.careerform.formanalysis.application.InteractionCandidatePolicy.validStructure;
import static com.careerform.formanalysis.application.InteractionCandidatePolicy.validStructureAction;

import java.util.HashSet;
import java.util.Set;

import org.springframework.util.StringUtils;

import com.careerform.formanalysis.dto.InteractionDecisionRequest;
import com.careerform.formanalysis.dto.InteractionDecisionRequest.Candidate;
import com.careerform.formanalysis.dto.InteractionDecisionRequest.Control;
import com.careerform.formanalysis.dto.InteractionDecisionRequest.Decision;
import com.careerform.formanalysis.dto.InteractionDecisionRequest.Element;
import com.careerform.formanalysis.dto.InteractionDecisionRequest.Role;
import com.careerform.formanalysis.exception.InvalidSnapshotException;

/** AI에게 묻기 전에 요청의 형식, 개수 상한, 역할과 후보의 조합을 검사한다. */
final class InteractionRequestValidator {

    static final int SCHEMA_VERSION = 2;
    private static final int MAX_DECISIONS = 8;
    private static final int MAX_CANDIDATES_PER_DECISION = 24;
    private static final int MAX_CALENDAR_CANDIDATES_PER_DECISION = 8;
    private static final int MAX_TOTAL_CANDIDATES = 96;
    private static final int MAX_TOTAL_CALENDAR_CANDIDATES = 32;
    private static final Set<String> CANONICAL_FIELDS = new SupportedProfileFields().keys();
    private static final String INVALID_SNAPSHOT_MESSAGE = "동적 관찰 snapshot 관계를 확인할 수 없습니다";

    private InteractionRequestValidator() {
    }

    static void validate(InteractionDecisionRequest request) {
        if (request == null
            || request.schemaVersion() != SCHEMA_VERSION
            || request.site() == null
            || !StringUtils.hasText(request.snapshotId())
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
                || !StringUtils.hasText(decision.decisionId())
                || !isOpaqueId(decision.decisionId())
                || !decisionIds.add(decision.decisionId())
                || decision.role() == null
                || !StringUtils.hasText(decision.canonicalFieldKey())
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
                    || !StringUtils.hasText(candidate.candidateId())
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

    private static boolean isOpaqueId(String value) {
        return value != null
            && value.matches("[A-Za-z][A-Za-z0-9_-]{0,63}");
    }

    private static void invalidSnapshot() {
        throw new InvalidSnapshotException(INVALID_SNAPSHOT_MESSAGE);
    }
}
