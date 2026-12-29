package com.careerform.formanalysis.adapter.preparation.application.validator;

import java.util.HashSet;
import java.util.List;

import org.springframework.util.StringUtils;

import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest.ActionCandidate;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest.Section;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest;
import com.careerform.formanalysis.common.exception.InvalidSnapshotException;

/** 준비 분석 요청의 형식과 ID 중복을 검사한다. */
public final class PreparationRequestValidator {

    static final int SCHEMA_VERSION = 2;
    private static final String INVALID_SNAPSHOT_MESSAGE = "지원서 snapshot 관계를 확인할 수 없습니다";

    private PreparationRequestValidator() {
    }

    public static void validate(PreparationAnalysisRequest request) {
        validateHeader(request);
        request.sections().forEach(PreparationRequestValidator::validateSection);
        requireUnique(request.sections().stream().map(Section::sectionId).toList());
        List<ActionCandidate> candidates = request.actionCandidatesInTraversalOrder();
        candidates.forEach(PreparationRequestValidator::validateCandidate);
        requireUnique(candidates.stream().map(ActionCandidate::candidateId).toList());
    }

    private static void validateHeader(PreparationAnalysisRequest request) {
        require(request != null);
        require(request.schemaVersion() == SCHEMA_VERSION);
        require(StringUtils.hasText(request.snapshotId()));
        require(request.sections() != null);
        require(!request.sections().isEmpty());
    }

    private static void validateSection(Section section) {
        require(section != null);
        require(StringUtils.hasText(section.sectionId()));
        require(section.actionCandidates() != null);
    }

    private static void validateCandidate(ActionCandidate candidate) {
        require(candidate != null);
        require(StringUtils.hasText(candidate.candidateId()));
    }

    private static void requireUnique(List<String> ids) {
        require(new HashSet<>(ids).size() == ids.size());
    }

    private static void require(boolean condition) {
        if (!condition) {
            throw new InvalidSnapshotException(INVALID_SNAPSHOT_MESSAGE);
        }
    }
}
