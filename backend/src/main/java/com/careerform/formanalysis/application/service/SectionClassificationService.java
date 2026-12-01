package com.careerform.formanalysis.application.service;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.api.dto.request.SectionClassificationRequest;
import com.careerform.formanalysis.api.dto.response.SectionClassificationResponse;
import com.careerform.formanalysis.application.mapper.SectionClassificationMapper;
import com.careerform.formanalysis.application.port.model.SectionClassifier;
import com.careerform.formanalysis.application.port.model.SectionClassifier.Classification;
import com.careerform.formanalysis.application.routing.FormAnalysisRouter;
import com.careerform.formanalysis.application.routing.GenericRouteKind;
import com.careerform.formanalysis.application.validator.SectionClassificationRequestValidator;
import com.careerform.formanalysis.domain.SectionCategories;
import com.careerform.formanalysis.exception.ResolverException;
import com.careerform.formanalysis.exception.TokenLimitExceeded;

@Service
@RequiredArgsConstructor
public final class SectionClassificationService {

    private static final Logger log = LoggerFactory.getLogger(SectionClassificationService.class);

    private final Optional<SectionClassifier> classifier;
    private final FormAnalysisRouter router;
    private final SectionCategories categories;

    public SectionClassificationResponse classify(SectionClassificationRequest request) {
        SectionClassificationRequestValidator.validate(request);
        GenericRouteKind route = router.routeGeneric(request.site().host(), request.site().pathPattern());
        if (route == GenericRouteKind.STATIC_POLICY_PRESENT) {
            return SectionClassificationResponse.staticPolicyPresent(request.snapshotId());
        }
        if (route == GenericRouteKind.POLICY_UNAVAILABLE) {
            return SectionClassificationResponse.policyUnavailable(request.snapshotId());
        }
        SectionClassificationMapper mapper = new SectionClassificationMapper(categories);
        Map<String, Classification> answers = askClassifier(request, mapper);
        return SectionClassificationResponse.complete(request.snapshotId(), mapper.sections(request, answers));
    }

    /** 분류기가 없거나 실패하면 빈 답이고, 모든 섹션이 기권이 된다. */
    private Map<String, Classification> askClassifier(
        SectionClassificationRequest request,
        SectionClassificationMapper mapper
    ) {
        if (classifier.isEmpty()) {
            return Map.of();
        }
        try {
            return Objects.requireNonNullElse(classifier.get().classify(mapper.shapes(request)), Map.of());
        }
        catch (ResolverException | TokenLimitExceeded exception) {
            log.warn("GENERIC_SECTION_CLASSIFICATION_ABSTAINED reason={}", exception.getClass().getSimpleName());
            return Map.of();
        }
    }
}
