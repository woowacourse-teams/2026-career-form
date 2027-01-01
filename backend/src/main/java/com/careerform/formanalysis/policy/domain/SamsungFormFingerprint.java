package com.careerform.formanalysis.policy.domain;

import java.util.List;
import java.util.Set;

import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest;

/**
 * 삼성 확장 모듈이 보낸 요청인지 본다. 이 모듈은 단계마다 기본정보, 학력사항, 경력사항, 어학/자격 중 섹션 하나만 보낸다.
 * 어학/자격 섹션은 확장이 표 행을 직접 채우므로 필드 없이 온다.
 * 삼성 섹션 둘 이상을 함께 보내거나 다른 섹션이 섞이면 삼성 요청이 아니다.
 */
public final class SamsungFormFingerprint {
    public static final String BASIC_SECTION = "samsung-basic";
    public static final String EDUCATION_SECTION = "samsung-education";
    public static final String CAREER_SECTION = "samsung-career";
    public static final String CERTIFICATE_SECTION = "samsung-certificate";
    private static final Set<String> SECTIONS =
        Set.of(BASIC_SECTION, EDUCATION_SECTION, CAREER_SECTION, CERTIFICATE_SECTION);

    boolean matches(FieldsAnalysisRequest request) {
        return oneSamsungSection(request.sections().stream().map(FieldsAnalysisRequest.Section::sectionId).toList());
    }

    boolean matches(PreparationAnalysisRequest request) {
        return oneSamsungSection(
            request.sections().stream().map(PreparationAnalysisRequest.Section::sectionId).toList());
    }

    private static boolean oneSamsungSection(List<String> sectionIds) {
        return sectionIds.size() == 1 && SECTIONS.contains(sectionIds.get(0));
    }
}
