package com.careerform.formanalysis.generic.field.application.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import org.springframework.stereotype.Service;

import com.careerform.formanalysis.common.domain.FieldInteractionPolicy;
import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.generic.field.api.dto.response.GenericFieldsResponse.Diagnostics;
import com.careerform.formanalysis.generic.field.api.dto.response.GenericFieldsResponse.Field;
import com.careerform.formanalysis.generic.field.api.dto.response.GenericFieldsResponse;
import com.careerform.formanalysis.generic.field.application.mapper.GenericFieldsMapper;
import com.careerform.formanalysis.generic.field.application.port.FieldAnalyzer;
import com.careerform.formanalysis.generic.field.application.validator.GenericFieldsRequestValidator;
import com.careerform.formanalysis.generic.field.domain.FieldMapping;
import com.careerform.formanalysis.generic.field.domain.FieldMappings;
import com.careerform.formanalysis.generic.field.domain.GenericFieldPolicy;
import com.careerform.formanalysis.generic.field.domain.rule.CorrectionPipeline.Inferences;
import com.careerform.formanalysis.generic.field.domain.rule.CorrectionPipeline;
import com.careerform.formanalysis.policy.application.routing.FormAnalysisRouter;
import com.careerform.formanalysis.policy.application.routing.GenericRouteKind;

@Service
public final class GenericFieldsService {

    private final Optional<FieldAnalyzer> analyzer;
    private final FormAnalysisRouter router;
    private final CorrectionPipeline pipeline;
    private final GenericFieldsMapper mapper;

    public GenericFieldsService(
        Optional<FieldAnalyzer> analyzer,
        FormAnalysisRouter router,
        FieldInteractionPolicy interactionPolicy,
        ProfileFields profileFields
    ) {
        this.analyzer = analyzer;
        this.router = router;
        this.pipeline = new CorrectionPipeline(profileFields);
        this.mapper = new GenericFieldsMapper(new GenericFieldPolicy(interactionPolicy, profileFields));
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
        Map<String, FieldMapping> mappings = new HashMap<>();
        pipeline.beforeModel(request, mappings);
        FieldMappings answer = askModel(request);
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

    private FieldMappings askModel(GenericFieldsRequest request) {
        if (analyzer.isEmpty()) {
            return FieldMappings.empty();
        }
        return analyzer.get().resolve(request);
    }
}
