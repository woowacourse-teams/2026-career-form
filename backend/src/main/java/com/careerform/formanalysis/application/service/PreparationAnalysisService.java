package com.careerform.formanalysis.application.service;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.application.mapper.PreparationPlanMapper;
import com.careerform.formanalysis.application.routing.FormAnalysisRouter;
import com.careerform.formanalysis.application.validator.PreparationRequestValidator;
import com.careerform.formanalysis.application.validator.PreparationResolutionValidator;
import com.careerform.formanalysis.domain.ClientCapabilities;
import com.careerform.formanalysis.application.routing.RouteKind;
import com.careerform.formanalysis.application.routing.FormAnalysisRouter.ActionRoute;
import com.careerform.formanalysis.application.port.ActionResolver;
import com.careerform.formanalysis.application.port.ActionResolver.Resolution;
import com.careerform.formanalysis.api.dto.request.PreparationAnalysisRequest;
import com.careerform.formanalysis.api.dto.response.PreparationAnalysisResponse;
import com.careerform.formanalysis.api.dto.response.PreparationAnalysisResponse.Mode;
import com.careerform.formanalysis.application.exception.ResolverException;
import com.careerform.formanalysis.config.AnalysisProviderSelection;

@Service
@RequiredArgsConstructor
public final class PreparationAnalysisService {

    private final Optional<ActionResolver> resolver;
    private final FormAnalysisRouter router;
    private final AnalysisProviderSelection selection;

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
        Optional<ActionResolver> selected = selectResolver(route);
        if (selected.isEmpty()) {
            return PreparationAnalysisResponse.llmUnavailable(request.snapshotId());
        }
        Mode mode = route.kind() == RouteKind.ADAPTER ? Mode.ADAPTER : Mode.GENERIC;
        if (request.actionCandidatesInTraversalOrder().isEmpty()) {
            return PreparationAnalysisResponse.complete(request.snapshotId(), mode, List.of());
        }
        boolean addressSearch = capabilities.addressSearch() && mode == Mode.ADAPTER;
        return resolve(request, selected.get(), mode, addressSearch);
    }

    private Optional<ActionResolver> selectResolver(ActionRoute route) {
        if (route.kind() == RouteKind.ADAPTER) {
            return Optional.of(route.resolver());
        }
        if (!selection.enabled()) {
            return Optional.empty();
        }
        return resolver;
    }

    private PreparationAnalysisResponse resolve(
        PreparationAnalysisRequest request,
        ActionResolver selected,
        Mode mode,
        boolean addressSearch
    ) {
        try {
            Resolution resolution = selected.resolve(request);
            PreparationResolutionValidator.validate(request, resolution);
            return PreparationAnalysisResponse.complete(
                request.snapshotId(), mode, PreparationPlanMapper.inRequestOrder(request, resolution, addressSearch));
        }
        catch (ResolverException exception) {
            if (mode == Mode.ADAPTER) {
                return PreparationAnalysisResponse.adapterStructureMismatch(request.snapshotId());
            }
            return PreparationAnalysisResponse.llmUnavailable(request.snapshotId());
        }
    }
}
