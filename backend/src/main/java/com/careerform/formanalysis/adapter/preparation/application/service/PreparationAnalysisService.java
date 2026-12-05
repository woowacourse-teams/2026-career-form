package com.careerform.formanalysis.adapter.preparation.application.service;

import java.util.List;

import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.adapter.preparation.api.dto.request.ClientCapabilities;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest;
import com.careerform.formanalysis.adapter.preparation.api.dto.response.PreparationAnalysisResponse.Mode;
import com.careerform.formanalysis.adapter.preparation.api.dto.response.PreparationAnalysisResponse;
import com.careerform.formanalysis.adapter.preparation.application.mapper.PreparationPlanMapper;
import com.careerform.formanalysis.adapter.preparation.application.resolver.PreparationResolver.Resolution;
import com.careerform.formanalysis.adapter.preparation.application.resolver.PreparationResolver;
import com.careerform.formanalysis.adapter.preparation.application.validator.PreparationRequestValidator;
import com.careerform.formanalysis.adapter.preparation.application.validator.PreparationResolutionValidator;
import com.careerform.formanalysis.common.exception.AnalysisFailedException;
import com.careerform.formanalysis.policy.application.routing.FormAnalysisRouter.ActionRoute;
import com.careerform.formanalysis.policy.application.routing.FormAnalysisRouter;
import com.careerform.formanalysis.policy.application.routing.RouteKind;

@Service
@RequiredArgsConstructor
public final class PreparationAnalysisService {

    private final FormAnalysisRouter router;

    public PreparationAnalysisResponse analyze(PreparationAnalysisRequest request) {
        return analyze(request, ClientCapabilities.none());
    }

    public PreparationAnalysisResponse analyze(PreparationAnalysisRequest request, ClientCapabilities capabilities) {
        PreparationRequestValidator.validate(request);
        ActionRoute route = router.route(request);
        if (route.kind() == RouteKind.STRUCTURE_MISMATCH) {
            return PreparationAnalysisResponse.adapterStructureMismatch(request.snapshotId());
        }
        if (route.kind() == RouteKind.POLICY_UNAVAILABLE) {
            return PreparationAnalysisResponse.adapterPolicyUnavailable(request.snapshotId());
        }
        if (!route.adapter()) {
            return PreparationAnalysisResponse.llmUnavailable(request.snapshotId());
        }
        if (request.actionCandidatesInTraversalOrder().isEmpty()) {
            return PreparationAnalysisResponse.complete(request.snapshotId(), Mode.ADAPTER, List.of());
        }
        return resolve(request, route.resolver(), capabilities.addressSearch());
    }

    private PreparationAnalysisResponse resolve(
        PreparationAnalysisRequest request,
        PreparationResolver selected,
        boolean addressSearch
    ) {
        try {
            Resolution resolution = selected.resolve(request);
            PreparationResolutionValidator.validate(request, resolution);
            return PreparationAnalysisResponse.complete(
                request.snapshotId(), Mode.ADAPTER, PreparationPlanMapper.inRequestOrder(request, resolution, addressSearch));
        }
        catch (AnalysisFailedException exception) {
            return PreparationAnalysisResponse.adapterStructureMismatch(request.snapshotId());
        }
    }
}
