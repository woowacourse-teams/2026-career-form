package com.careerform.formanalysis.application.port.model;

import java.util.List;
import java.util.Map;

import com.careerform.formanalysis.api.dto.request.SectionClassificationRequest.ControlKind;

/** 정제된 섹션 구조를 범주로 분류하는 공급자 포트다. 결과 키는 sectionId다. */
public interface SectionClassifier {

    public Map<String, Classification> classify(List<SectionShape> sections);

    public record SectionShape(
        String sectionId,
        String parentSectionId,
        String title,
        List<String> labels,
        List<ControlKind> controlKinds,
        boolean repeated
    ) {
    }

    public record Classification(String category, double confidence) {
    }
}
