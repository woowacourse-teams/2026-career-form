package com.careerform.formanalysis.generic.section.application.service;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.common.exception.AnalysisFailedException;
import com.careerform.formanalysis.common.exception.TokenLimitExceededException;
import com.careerform.formanalysis.generic.section.api.dto.request.SectionClassificationRequest;
import com.careerform.formanalysis.generic.section.api.dto.response.SectionClassificationResponse;
import com.careerform.formanalysis.generic.section.application.mapper.SectionClassificationMapper;
import com.careerform.formanalysis.generic.section.application.port.SectionAnalyzer.Classification;
import com.careerform.formanalysis.generic.section.application.port.SectionAnalyzer;
import com.careerform.formanalysis.generic.section.application.validator.SectionClassificationRequestValidator;
import com.careerform.formanalysis.policy.application.routing.FormAnalysisRouter;
import com.careerform.formanalysis.policy.application.routing.GenericRouteKind;

@Service
@RequiredArgsConstructor
public final class SectionClassificationService {

    private static final Logger log = LoggerFactory.getLogger(SectionClassificationService.class);

    private final Optional<SectionAnalyzer> analyzer;
    private final FormAnalysisRouter router;
    private final SectionClassificationMapper mapper;

    public SectionClassificationResponse classify(SectionClassificationRequest request) {
        SectionClassificationRequestValidator.validate(request);
        GenericRouteKind route = router.routeGeneric(request.site().host(), request.site().pathPattern());
        if (route == GenericRouteKind.STATIC_POLICY_PRESENT) {
            return SectionClassificationResponse.staticPolicyPresent(request.snapshotId());
        }
        if (route == GenericRouteKind.POLICY_UNAVAILABLE) {
            return SectionClassificationResponse.policyUnavailable(request.snapshotId());
        }
        Map<String, Classification> answers = askClassifier(request);
        return SectionClassificationResponse.complete(request.snapshotId(), mapper.sections(request, answers));
    }

    /** 분류기가 없거나 실패하면 빈 답이고, 모든 섹션이 기권이 된다. */
    private Map<String, Classification> askClassifier(SectionClassificationRequest request) {
        if (analyzer.isEmpty()) {
            return Map.of();
        }
        try {
            return Objects.requireNonNullElse(analyzer.get().classify(mapper.shapes(request)), Map.of());
        }
        catch (AnalysisFailedException | TokenLimitExceededException exception) {
            log.warn("GENERIC_SECTION_CLASSIFICATION_ABSTAINED reason={}", exception.getClass().getSimpleName());
            return Map.of();
        }
    }
}
