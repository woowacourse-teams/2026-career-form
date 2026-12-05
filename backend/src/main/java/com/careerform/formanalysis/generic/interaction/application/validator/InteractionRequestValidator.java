package com.careerform.formanalysis.generic.interaction.application.validator;

import static com.careerform.formanalysis.generic.interaction.domain.InteractionCandidateRules.validCalendarCandidate;
import static com.careerform.formanalysis.generic.interaction.domain.InteractionCandidateRules.validStructure;
import static com.careerform.formanalysis.generic.interaction.domain.InteractionCandidateRules.validStructureAction;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import org.springframework.util.StringUtils;

import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.common.exception.InvalidSnapshotException;
import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest.Candidate;
import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest.Control;
import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest.Decision;
import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest.Element;
import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest.Role;
import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest;

/** AI에게 묻기 전에 요청의 형식, 개수 상한, 역할과 후보의 조합을 검사한다. */
public final class InteractionRequestValidator {

    static final int SCHEMA_VERSION = 2;
    private static final int MAX_DECISIONS = 8;
    private static final int MAX_CANDIDATES_PER_DECISION = 24;
    private static final int MAX_CALENDAR_CANDIDATES_PER_DECISION = 8;
    private static final int MAX_TOTAL_CANDIDATES = 96;
    private static final int MAX_TOTAL_CALENDAR_CANDIDATES = 32;
    private static final Set<String> CANONICAL_FIELDS = new ProfileFields().keys();
    private static final String INVALID_SNAPSHOT_MESSAGE = "동적 관찰 snapshot 관계를 확인할 수 없습니다";

    private InteractionRequestValidator() {
    }

    public static void validate(InteractionDecisionRequest request) {
        validateHeader(request);
        request.decisions().forEach(InteractionRequestValidator::validateDecision);
        validateUniqueIds(request.decisions());
        validateTotalCounts(request.decisions());
    }

    private static void validateHeader(InteractionDecisionRequest request) {
        require(request != null);
        require(request.schemaVersion() == SCHEMA_VERSION);
        require(request.site() != null);
        require(StringUtils.hasText(request.snapshotId()));
        require(request.decisions() != null);
        require(!request.decisions().isEmpty());
        require(request.decisions().size() <= MAX_DECISIONS);
    }

    private static void validateDecision(Decision decision) {
        require(decision != null);
        require(isOpaqueId(decision.decisionId()));
        require(decision.role() != null);
        require(StringUtils.hasText(decision.canonicalFieldKey()));
        require(CANONICAL_FIELDS.contains(decision.canonicalFieldKey()));
        validateCandidateCount(decision);
        validateTargetKind(decision);
        decision.candidates().forEach(candidate -> validateCandidate(decision.role(), candidate));
    }

    private static void validateCandidateCount(Decision decision) {
        require(decision.candidates() != null);
        require(!decision.candidates().isEmpty());
        require(decision.candidates().size() <= MAX_CANDIDATES_PER_DECISION);
        if (decision.role().calendar()) {
            require(decision.candidates().size() <= MAX_CALENDAR_CANDIDATES_PER_DECISION);
        }
    }

    /** 학력 구분은 행 구분 선택 문제에만, 그리고 반드시 있어야 한다. */
    private static void validateTargetKind(Decision decision) {
        boolean rowKind = decision.role() == Role.ROW_KIND_OPTION;
        require(rowKind == (decision.targetKind() != null));
    }

    private static void validateCandidate(Role role, Candidate candidate) {
        validateRequiredValues(candidate);
        if (role.searchResult()) {
            validateSearchResult(candidate);
        }
        if (role.calendar()) {
            validateCalendar(role, candidate);
        }
        else {
            require(candidate.calendarStructure() == null);
        }
        validateElementKind(role, candidate);
    }

    private static void validateRequiredValues(Candidate candidate) {
        require(candidate != null);
        require(isOpaqueId(candidate.candidateId()));
        require(candidate.element() != null);
        require(candidate.control() != null);
        require(candidate.visibility() != null);
        require(candidate.relationToTarget() != null);
    }

    private static void validateSearchResult(Candidate candidate) {
        require(candidate.semanticContext() == null);
        require(validStructure(candidate.structure()));
    }

    private static void validateCalendar(Role role, Candidate candidate) {
        require(candidate.semanticContext() == null);
        require(candidate.structure() == null);
        require(validCalendarCandidate(role, candidate));
    }

    /** 드롭다운 옵션은 행 구분 선택에만 쓰고, 추가·펼침 역할은 누를 수 있는 버튼이어야 한다. */
    private static void validateElementKind(Role role, Candidate candidate) {
        if (role == Role.ROW_KIND_OPTION) {
            require(candidate.selectOption());
            return;
        }
        require(candidate.element() != Element.SELECT);
        require(candidate.control() != Control.OPTION);
        if (role.structureAction()) {
            require(validStructureAction(candidate));
        }
    }

    private static void validateUniqueIds(List<Decision> decisions) {
        requireUnique(decisions.stream().map(Decision::decisionId).toList());
        requireUnique(decisions.stream()
            .flatMap(decision -> decision.candidates().stream())
            .map(Candidate::candidateId)
            .toList());
    }

    private static void requireUnique(List<String> ids) {
        require(new HashSet<>(ids).size() == ids.size());
    }

    private static void validateTotalCounts(List<Decision> decisions) {
        require(countCandidates(decisions.stream()) <= MAX_TOTAL_CANDIDATES);
        require(countCandidates(decisions.stream().filter(decision -> decision.role().calendar()))
            <= MAX_TOTAL_CALENDAR_CANDIDATES);
    }

    private static int countCandidates(Stream<Decision> decisions) {
        return decisions.mapToInt(decision -> decision.candidates().size()).sum();
    }

    private static boolean isOpaqueId(String value) {
        return value != null
            && value.matches("[A-Za-z][A-Za-z0-9_-]{0,63}");
    }

    private static void require(boolean condition) {
        if (!condition) {
            throw new InvalidSnapshotException(INVALID_SNAPSHOT_MESSAGE);
        }
    }
}
