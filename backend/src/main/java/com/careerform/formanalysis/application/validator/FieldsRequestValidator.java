package com.careerform.formanalysis.application.validator;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import org.springframework.util.StringUtils;

import com.careerform.formanalysis.api.dto.request.FieldsAnalysisRequest;
import com.careerform.formanalysis.api.dto.request.FieldsAnalysisRequest.FieldCandidate;
import com.careerform.formanalysis.api.dto.request.FieldsAnalysisRequest.RepeatContext;
import com.careerform.formanalysis.api.dto.request.FieldsAnalysisRequest.Section;
import com.careerform.formanalysis.api.dto.request.FieldsAnalysisRequest.SemanticContext;
import com.careerform.formanalysis.application.exception.InvalidSnapshotException;

/** 필드 분석 요청의 형식, 후보 ID 중복, 반복 행 정보를 검사한다. */
public final class FieldsRequestValidator {

    static final int SCHEMA_VERSION = 2;
    private static final String INVALID_SNAPSHOT_MESSAGE = "지원서 snapshot 관계를 확인할 수 없습니다";

    private FieldsRequestValidator() {
    }

    public static void validate(FieldsAnalysisRequest request) {
        validateHeader(request);
        request.sections().forEach(FieldsRequestValidator::validateSection);
        List<FieldCandidate> candidates = request.fieldCandidatesInTraversalOrder();
        candidates.forEach(FieldsRequestValidator::validateCandidate);
        requireUniqueIds(candidates);
        requireConsistentRowCounts(candidates);
    }

    private static void validateHeader(FieldsAnalysisRequest request) {
        require(request != null);
        require(request.schemaVersion() == SCHEMA_VERSION);
        require(StringUtils.hasText(request.snapshotId()));
        require(request.sections() != null);
        require(!request.sections().isEmpty());
    }

    private static void validateSection(Section section) {
        require(section != null);
        require(StringUtils.hasText(section.sectionId()));
        require(section.fields() != null);
    }

    private static void validateCandidate(FieldCandidate candidate) {
        require(candidate != null);
        require(StringUtils.hasText(candidate.candidateId()));
        RepeatContext repeat = repeatOf(candidate);
        if (repeat != null) {
            validateRepeat(repeat);
        }
    }

    private static void validateRepeat(RepeatContext repeat) {
        require(StringUtils.hasText(repeat.groupId()));
        require(repeat.rowIndex() != null);
        require(repeat.rowCount() != null);
        require(repeat.rowIndex() < repeat.rowCount());
    }

    private static void requireUniqueIds(List<FieldCandidate> candidates) {
        List<String> ids = candidates.stream().map(FieldCandidate::candidateId).toList();
        require(new HashSet<>(ids).size() == ids.size());
    }

    /** 같은 반복 묶음은 어느 후보에서나 행 수가 같아야 한다. */
    private static void requireConsistentRowCounts(List<FieldCandidate> candidates) {
        Map<String, Integer> rowCounts = new HashMap<>();
        for (FieldCandidate candidate : candidates) {
            RepeatContext repeat = repeatOf(candidate);
            if (repeat == null) {
                continue;
            }
            Integer known = rowCounts.putIfAbsent(repeat.groupId(), repeat.rowCount());
            require(known == null || known.equals(repeat.rowCount()));
        }
    }

    private static RepeatContext repeatOf(FieldCandidate candidate) {
        SemanticContext context = candidate.semanticContext();
        if (context == null) {
            return null;
        }
        return context.repeat();
    }

    private static void require(boolean condition) {
        if (!condition) {
            throw new InvalidSnapshotException(INVALID_SNAPSHOT_MESSAGE);
        }
    }
}
