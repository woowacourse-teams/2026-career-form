package com.careerform.formanalysis.policy.domain;

import java.util.List;

import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest;

/** 커리어링크 확장 모듈이 보낸 요청인지 본다. 이 모듈은 기본정보 섹션 하나만 보낸다. */
public final class CareerlinkFormFingerprint {
    public static final String PERSONAL_SECTION = "careerlink-personal";

    boolean matches(FieldsAnalysisRequest request) {
        return onlyPersonalSection(request.sections().stream().map(FieldsAnalysisRequest.Section::sectionId).toList());
    }

    boolean matches(PreparationAnalysisRequest request) {
        return onlyPersonalSection(
            request.sections().stream().map(PreparationAnalysisRequest.Section::sectionId).toList());
    }

    private static boolean onlyPersonalSection(List<String> sectionIds) {
        return sectionIds.equals(List.of(PERSONAL_SECTION));
    }
}
