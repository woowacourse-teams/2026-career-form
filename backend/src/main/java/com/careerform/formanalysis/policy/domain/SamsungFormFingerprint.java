package com.careerform.formanalysis.policy.domain;

import java.util.List;

import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest;

/** 삼성 확장 모듈이 보낸 요청인지 본다. 이 모듈은 기본정보 섹션 하나만 보낸다. */
public final class SamsungFormFingerprint {
    public static final String BASIC_SECTION = "samsung-basic";

    boolean matches(FieldsAnalysisRequest request) {
        return onlyBasicSection(request.sections().stream().map(FieldsAnalysisRequest.Section::sectionId).toList());
    }

    boolean matches(PreparationAnalysisRequest request) {
        return onlyBasicSection(
            request.sections().stream().map(PreparationAnalysisRequest.Section::sectionId).toList());
    }

    private static boolean onlyBasicSection(List<String> sectionIds) {
        return sectionIds.equals(List.of(BASIC_SECTION));
    }
}
