package com.careerform.formanalysis.policy.domain;

import java.util.List;

import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest;

/**
 * 삼성 확장 모듈이 보낸 요청인지 본다. 이 모듈은 단계마다 기본정보 또는 학력사항 섹션 하나만 보낸다.
 * 두 섹션을 함께 보내거나 다른 섹션이 섞이면 삼성 요청이 아니다.
 */
public final class SamsungFormFingerprint {
    public static final String BASIC_SECTION = "samsung-basic";
    public static final String EDUCATION_SECTION = "samsung-education";

    boolean matches(FieldsAnalysisRequest request) {
        return oneSamsungSection(request.sections().stream().map(FieldsAnalysisRequest.Section::sectionId).toList());
    }

    boolean matches(PreparationAnalysisRequest request) {
        return oneSamsungSection(
            request.sections().stream().map(PreparationAnalysisRequest.Section::sectionId).toList());
    }

    private static boolean oneSamsungSection(List<String> sectionIds) {
        return sectionIds.equals(List.of(BASIC_SECTION)) || sectionIds.equals(List.of(EDUCATION_SECTION));
    }
}
