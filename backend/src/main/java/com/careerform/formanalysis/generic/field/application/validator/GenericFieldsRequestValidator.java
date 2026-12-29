package com.careerform.formanalysis.generic.field.application.validator;

import java.util.HashSet;
import java.util.Set;

import com.careerform.formanalysis.common.exception.InvalidSnapshotException;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.FieldCandidate;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Section;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest;

/** 범용 칸 요청의 섹션 관계와 ID 중복을 검사한다. */
public final class GenericFieldsRequestValidator {

    private GenericFieldsRequestValidator() {
    }

    public static void validate(GenericFieldsRequest request) {
        Set<String> sectionIds = new HashSet<>();
        for (Section section : request.sections()) {
            if (!sectionIds.add(section.sectionId())) {
                invalid();
            }
        }
        for (Section section : request.sections()) {
            String parent = section.parentSectionId();
            if (parent != null && (parent.equals(section.sectionId()) || !sectionIds.contains(parent))) {
                invalid();
            }
        }
        Set<String> candidateIds = new HashSet<>();
        for (FieldCandidate candidate : request.fieldCandidatesInTraversalOrder()) {
            if (!candidateIds.add(candidate.candidateId())) {
                invalid();
            }
        }
    }

    private static void invalid() {
        throw new InvalidSnapshotException("범용 칸 구조 요청을 처리할 수 없습니다");
    }
}
