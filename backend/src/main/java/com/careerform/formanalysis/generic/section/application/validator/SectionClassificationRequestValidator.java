package com.careerform.formanalysis.generic.section.application.validator;

import java.util.HashSet;
import java.util.Set;

import com.careerform.formanalysis.common.exception.InvalidSnapshotException;
import com.careerform.formanalysis.generic.section.api.dto.request.SectionClassificationRequest.Section;
import com.careerform.formanalysis.generic.section.api.dto.request.SectionClassificationRequest;

/** 범용 섹션 분류 요청의 버전, 섹션 ID 중복, 상위 섹션 관계를 검사한다. */
public final class SectionClassificationRequestValidator {

    private static final int SCHEMA_VERSION = 1;

    private SectionClassificationRequestValidator() {
    }

    public static void validate(SectionClassificationRequest request) {
        require(request.schemaVersion() == SCHEMA_VERSION);
        Set<String> ids = new HashSet<>();
        for (Section section : request.sections()) {
            require(ids.add(section.sectionId()));
        }
        for (Section section : request.sections()) {
            validateParent(section, ids);
        }
    }

    private static void validateParent(Section section, Set<String> ids) {
        String parent = section.parentSectionId();
        if (parent == null) {
            return;
        }
        require(!parent.equals(section.sectionId()));
        require(ids.contains(parent));
    }

    private static void require(boolean condition) {
        if (!condition) {
            throw new InvalidSnapshotException("범용 섹션 구조 요청을 처리할 수 없습니다");
        }
    }
}
