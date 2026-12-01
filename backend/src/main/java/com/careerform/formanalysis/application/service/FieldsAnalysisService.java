package com.careerform.formanalysis.application.service;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.application.mapper.FieldAnalysisAssembler;
import com.careerform.formanalysis.application.routing.FormAnalysisRouter;
import com.careerform.formanalysis.application.validator.FieldsRequestValidator;
import com.careerform.formanalysis.application.validator.FieldsResolutionValidator;
import com.careerform.formanalysis.domain.FieldInteractionPolicy;
import com.careerform.formanalysis.application.routing.RouteKind;
import com.careerform.formanalysis.domain.SupportedProfileFields;
import com.careerform.formanalysis.application.routing.FormAnalysisRouter.FieldRoute;
import com.careerform.formanalysis.application.port.policy.ExecutionPolicySource;
import com.careerform.formanalysis.application.port.FieldMappingResolver;
import com.careerform.formanalysis.application.port.FieldMappingResolver.Resolution;
import com.careerform.formanalysis.api.dto.request.FieldsAnalysisRequest;
import com.careerform.formanalysis.api.dto.request.FieldsAnalysisRequest.Site;
import com.careerform.formanalysis.api.dto.response.FieldsAnalysisResponse;
import com.careerform.formanalysis.api.dto.response.FieldsAnalysisResponse.FieldAnalysis;
import com.careerform.formanalysis.api.dto.response.FieldsAnalysisResponse.MappingStatus;
import com.careerform.formanalysis.api.dto.response.FieldsAnalysisResponse.Mode;
import com.careerform.formanalysis.exception.ResolverException;
import com.careerform.formanalysis.config.AnalysisProviderSelection;

@Service
@RequiredArgsConstructor
public final class FieldsAnalysisService {

    private final Optional<FieldMappingResolver> resolver;
    private final FormAnalysisRouter router;
    private final FieldInteractionPolicy interactionPolicy;
    private final SupportedProfileFields supportedProfileFields;
    private final AnalysisProviderSelection selection;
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
        Optional<FieldMappingResolver> selected = selectResolver(route);
        if (selected.isEmpty()) {
            return FieldsAnalysisResponse.llmUnavailable(request.snapshotId());
        }
        Mode mode = route.kind() == RouteKind.ADAPTER ? Mode.ADAPTER : Mode.GENERIC;
        if (request.fieldCandidatesInTraversalOrder().isEmpty()) {
            return completedResponse(request, route, mode, List.of());
        }
        return resolve(request, selected.get(), route, mode);
    }

    private Optional<FieldMappingResolver> selectResolver(FieldRoute route) {
        if (route.kind() == RouteKind.ADAPTER) {
            return Optional.of(route.resolver());
        }
        if (!selection.enabled()) {
            return Optional.empty();
        }
        return resolver;
    }

    private FieldsAnalysisResponse resolve(
        FieldsAnalysisRequest request,
        FieldMappingResolver selected,
        FieldRoute route,
        Mode mode
    ) {
        try {
            Resolution resolution = selected.resolve(request);
            FieldsResolutionValidator.validate(request, resolution, supportedProfileFields);
            return completedResponse(request, route, mode, analyses(request, resolution, route, mode));
        }
        catch (ResolverException exception) {
            if (mode == Mode.ADAPTER) {
                return FieldsAnalysisResponse.adapterStructureMismatch(request.snapshotId());
            }
            return FieldsAnalysisResponse.llmUnavailable(request.snapshotId());
        }
    }

    /** 성공 응답에는 router가 정한 실행 정책을 담는다. 없으면 analyze가 찾아 붙인다. */
    private static FieldsAnalysisResponse completedResponse(
        FieldsAnalysisRequest request,
        FieldRoute route,
        Mode mode,
        List<FieldAnalysis> fields
    ) {
        return FieldsAnalysisResponse.complete(request.snapshotId(), mode, fields)
            .withExecutionPolicy(route.executionPolicy());
    }

    private List<FieldAnalysis> analyses(
        FieldsAnalysisRequest request,
        Resolution resolution,
        FieldRoute route,
        Mode mode
    ) {
        MappingStatus status = mode == Mode.ADAPTER ? MappingStatus.ADAPTER_VERIFIED : MappingStatus.LLM_SUGGESTED;
        FieldAnalysisAssembler mapper = new FieldAnalysisAssembler(interactionPolicy, supportedProfileFields);
        return mapper.inRequestOrder(request, resolution, status, route.greeting());
    }
}
