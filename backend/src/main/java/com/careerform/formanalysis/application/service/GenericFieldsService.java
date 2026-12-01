package com.careerform.formanalysis.application.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import org.springframework.stereotype.Service;

import com.careerform.formanalysis.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.api.dto.response.GenericFieldsResponse;
import com.careerform.formanalysis.api.dto.response.GenericFieldsResponse.Diagnostics;
import com.careerform.formanalysis.api.dto.response.GenericFieldsResponse.Field;
import com.careerform.formanalysis.application.mapper.GenericFieldMapper;
import com.careerform.formanalysis.application.routing.FormAnalysisRouter;
import com.careerform.formanalysis.application.routing.GenericRouteKind;
import com.careerform.formanalysis.application.correction.GenericCorrectionPipeline;
import com.careerform.formanalysis.application.correction.GenericCorrectionPipeline.Inferences;
import com.careerform.formanalysis.application.validator.GenericFieldsRequestValidator;
import com.careerform.formanalysis.domain.FieldInteractionPolicy;
import com.careerform.formanalysis.domain.GenericFieldPolicy;
import com.careerform.formanalysis.domain.SupportedProfileFields;
import com.careerform.formanalysis.infrastructure.llm.ChoiceFieldResolver;
import com.careerform.formanalysis.infrastructure.llm.ChoiceFieldResolver.Mapping;
import com.careerform.formanalysis.infrastructure.llm.ChoiceFieldResolver.Resolution;

@Service
public final class GenericFieldsService {

    private final Optional<ChoiceFieldResolver> resolver;
    private final FormAnalysisRouter router;
    private final GenericCorrectionPipeline pipeline;
    private final GenericFieldMapper mapper;

    public GenericFieldsService(
        Optional<ChoiceFieldResolver> resolver,
        FormAnalysisRouter router,
        FieldInteractionPolicy interactionPolicy,
        SupportedProfileFields supportedProfileFields
    ) {
        this.resolver = resolver;
        this.router = router;
        this.pipeline = new GenericCorrectionPipeline(supportedProfileFields);
        this.mapper = new GenericFieldMapper(new GenericFieldPolicy(interactionPolicy, supportedProfileFields));
    }

    public GenericFieldsResponse analyze(GenericFieldsRequest request) {
        GenericFieldsRequestValidator.validate(request);
        GenericRouteKind route = router.routeGeneric(request.site().host(), request.site().pathPattern());
        if (route == GenericRouteKind.STATIC_POLICY_PRESENT) {
            return GenericFieldsResponse.staticPolicyPresent(request.snapshotId());
        }
        if (route == GenericRouteKind.POLICY_UNAVAILABLE) {
            return GenericFieldsResponse.policyUnavailable(request.snapshotId());
        }
        return analyzeGeneric(request);
    }

    private GenericFieldsResponse analyzeGeneric(GenericFieldsRequest request) {
        long startedAt = System.nanoTime();
        Map<String, Mapping> mappings = new HashMap<>();
        pipeline.beforeModel(request, mappings);
        Resolution answer = askModel(request);
        // 구조만으로 정한 답은 모델의 답이 덮어쓰지 않는다.
        answer.mappings().forEach(mappings::putIfAbsent);
        Inferences inferences = pipeline.afterModel(request, mappings);
        List<Field> fields = mapper.inRequestOrder(request, mappings, inferences);
        Diagnostics diagnostics = new Diagnostics(answer.modelCalls(), elapsedMs(startedAt));
        return GenericFieldsResponse.complete(request.snapshotId(), fields, diagnostics);
    }

    private static long elapsedMs(long startedAt) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
    }

    private Resolution askModel(GenericFieldsRequest request) {
        if (resolver.isEmpty()) {
            return Resolution.empty();
        }
        return resolver.get().resolve(request);
    }
}
