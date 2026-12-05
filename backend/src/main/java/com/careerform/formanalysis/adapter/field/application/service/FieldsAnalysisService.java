package com.careerform.formanalysis.adapter.field.application.service;

import java.util.List;

import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.Site;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest;
import com.careerform.formanalysis.adapter.field.api.dto.response.FieldsAnalysisResponse.FieldAnalysis;
import com.careerform.formanalysis.adapter.field.api.dto.response.FieldsAnalysisResponse.MappingStatus;
import com.careerform.formanalysis.adapter.field.api.dto.response.FieldsAnalysisResponse.Mode;
import com.careerform.formanalysis.adapter.field.api.dto.response.FieldsAnalysisResponse;
import com.careerform.formanalysis.adapter.field.application.mapper.FieldsAnalysisMapper;
import com.careerform.formanalysis.adapter.field.application.resolver.FieldMappingResolver.Resolution;
import com.careerform.formanalysis.adapter.field.application.validator.FieldsRequestValidator;
import com.careerform.formanalysis.adapter.field.application.validator.FieldsResolutionValidator;
import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.common.exception.AnalysisFailedException;
import com.careerform.formanalysis.policy.application.port.ExecutionPolicySource;
import com.careerform.formanalysis.policy.application.routing.FormAnalysisRouter.FieldRoute;
import com.careerform.formanalysis.policy.application.routing.FormAnalysisRouter;
import com.careerform.formanalysis.policy.application.routing.RouteKind;

@Service
@RequiredArgsConstructor
public final class FieldsAnalysisService {

    private final FormAnalysisRouter router;
    private final FieldsAnalysisMapper mapper;
    private final ProfileFields profileFields;
    private final ExecutionPolicySource executionPolicies;

    public FieldsAnalysisResponse analyze(FieldsAnalysisRequest request) {
        FieldsRequestValidator.validate(request);
        return attachExecutionPolicy(request, analyzeByRoute(request));
    }

    /** router가 담지 않은 회사 전용 응답에만 실행 정책을 찾아 붙인다. */
    private FieldsAnalysisResponse attachExecutionPolicy(FieldsAnalysisRequest request, FieldsAnalysisResponse response) {
        if (!response.needsExecutionPolicy()) {
            return response;
        }
        Site site = request.site();
        return response.withExecutionPolicy(executionPolicies.find(site.host(), site.pathPattern()));
    }

    private FieldsAnalysisResponse analyzeByRoute(FieldsAnalysisRequest request) {
        FieldRoute route = router.route(request);
        if (route.kind() == RouteKind.STRUCTURE_MISMATCH) {
            return FieldsAnalysisResponse.adapterStructureMismatch(request.snapshotId());
        }
        if (route.kind() == RouteKind.POLICY_UNAVAILABLE) {
            return FieldsAnalysisResponse.adapterPolicyUnavailable(request.snapshotId());
        }
        if (!route.adapter()) {
            return FieldsAnalysisResponse.llmUnavailable(request.snapshotId());
        }
        if (request.fieldCandidatesInTraversalOrder().isEmpty()) {
            return completedResponse(request, route, List.of());
        }
        return resolve(request, route);
    }

    private FieldsAnalysisResponse resolve(FieldsAnalysisRequest request, FieldRoute route) {
        try {
            Resolution resolution = route.resolver().resolve(request);
            FieldsResolutionValidator.validate(request, resolution, profileFields);
            return completedResponse(request, route, analyses(request, resolution, route));
        }
        catch (AnalysisFailedException exception) {
            return FieldsAnalysisResponse.adapterStructureMismatch(request.snapshotId());
        }
    }

    /** 성공 응답에는 router가 정한 실행 정책을 담는다. 없으면 analyze가 찾아 붙인다. */
    private static FieldsAnalysisResponse completedResponse(
        FieldsAnalysisRequest request,
        FieldRoute route,
        List<FieldAnalysis> fields
    ) {
        return FieldsAnalysisResponse.complete(request.snapshotId(), Mode.ADAPTER, fields)
            .withExecutionPolicy(route.executionPolicy());
    }

    private List<FieldAnalysis> analyses(
        FieldsAnalysisRequest request,
        Resolution resolution,
        FieldRoute route
    ) {
        return mapper.inRequestOrder(request, resolution, MappingStatus.ADAPTER_VERIFIED, route.greeting());
    }
}
