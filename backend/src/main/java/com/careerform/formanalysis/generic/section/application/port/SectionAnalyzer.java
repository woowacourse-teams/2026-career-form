package com.careerform.formanalysis.generic.section.application.port;

import java.util.List;
import java.util.Map;

import com.careerform.formanalysis.generic.section.api.dto.request.SectionClassificationRequest.ControlKind;

/** 범용 섹션 분류. 정제된 섹션 구조를 범주로 분류한다. 결과 키는 sectionId다. 구현은 모델별로 둔다. */
public interface SectionAnalyzer {

    Map<String, Classification> classify(List<SectionShape> sections);

    record SectionShape(
        String sectionId,
        String parentSectionId,
        String title,
        List<String> labels,
        List<ControlKind> controlKinds,
        boolean repeated
    ) {
    }

    record Classification(String category, double confidence) {
    }
}
