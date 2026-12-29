package com.careerform.formanalysis.generic.section.application.mapper;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.common.domain.SectionCategories;
import com.careerform.formanalysis.common.masking.ProviderSemanticSanitizer;
import com.careerform.formanalysis.generic.section.api.dto.request.SectionClassificationRequest;
import com.careerform.formanalysis.generic.section.api.dto.response.SectionClassificationResponse;
import com.careerform.formanalysis.generic.section.application.port.SectionAnalyzer.Classification;
import com.careerform.formanalysis.generic.section.application.port.SectionAnalyzer.SectionShape;

/** 요청을 분류기에 보낼 비식별 섹션 구조로, 분류 답을 응답 섹션으로 옮긴다. */
@Component
@RequiredArgsConstructor
public final class SectionClassificationMapper {

    private final SectionCategories categories;

    public List<SectionShape> shapes(SectionClassificationRequest request) {
        return request.sections().stream().map(section -> new SectionShape(
            section.sectionId(),
            section.parentSectionId(),
            ProviderSemanticSanitizer.sanitize(section.title()),
            section.labels().stream().map(ProviderSemanticSanitizer::sanitize)
                .filter(Objects::nonNull).distinct().toList(),
            List.copyOf(section.controlKinds()),
            section.repeated()
        )).toList();
    }

    /** 요청의 섹션 순서대로 옮긴다. */
    public List<SectionClassificationResponse.Section> sections(
        SectionClassificationRequest request,
        Map<String, Classification> answers
    ) {
        return request.sections().stream()
            .map(section -> toSection(section.sectionId(), answers.get(section.sectionId())))
            .toList();
    }

    /** 답이 없거나 모르는 범주거나 신뢰도가 범위를 벗어나면 기권이다. */
    private SectionClassificationResponse.Section toSection(String sectionId, Classification classification) {
        if (classification == null || !categories.contains(classification.category())
            || !probability(classification.confidence())) {
            return SectionClassificationResponse.Section.abstained(sectionId);
        }
        return SectionClassificationResponse.Section.of(
            sectionId, classification.category(), classification.confidence());
    }

    private static boolean probability(double value) {
        return Double.isFinite(value) && value >= 0 && value <= 1;
    }
}
