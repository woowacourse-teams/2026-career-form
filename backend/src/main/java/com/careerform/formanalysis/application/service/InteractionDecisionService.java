package com.careerform.formanalysis.application.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.application.mapper.InteractionObservationProjector;
import com.careerform.formanalysis.application.routing.FormAnalysisRouter;
import com.careerform.formanalysis.application.routing.GenericRouteKind;
import com.careerform.formanalysis.application.mapper.InteractionObservationProjector.Projection;
import com.careerform.formanalysis.application.port.InteractionDecisionProvider;
import com.careerform.formanalysis.application.port.InteractionDecisionProvider.Resolution;
import com.careerform.formanalysis.application.port.InteractionDecisionProvider.Result;
import com.careerform.formanalysis.application.port.InteractionDecisionProvider.Selected;
import com.careerform.formanalysis.api.dto.request.InteractionDecisionRequest;
import com.careerform.formanalysis.api.dto.response.InteractionDecisionResponse;
import com.careerform.formanalysis.application.exception.InvalidSnapshotException;
import com.careerform.formanalysis.application.exception.ResolverException;
import com.careerform.formanalysis.application.validator.InteractionRequestValidator;
import com.careerform.formanalysis.application.validator.InteractionResolutionValidator;
import com.careerform.formanalysis.config.AnalysisProviderSelection;

@Service
@RequiredArgsConstructor
public final class InteractionDecisionService {

    private final Optional<InteractionDecisionProvider> provider;
    private final FormAnalysisRouter router;
    private final InteractionObservationProjector projector;
    private final AnalysisProviderSelection selection;

    /**
     * 화면에서 관찰한 후보 요소 중 각 역할에 맞는 것을 AI로 고른다.
     * 저장된 회사 정책이 있거나 정책을 확인할 수 없는 사이트는 AI를 호출하지 않는다.
     *
     * @param request snapshot. 사이트 정보와 문제(역할, 후보 요소) 목록을 담는다
     * @return 문제별 선택 또는 보류 결과. AI를 호출하지 않았거나 판단에 실패하면 그 사유를 담은 상태
     * @throws InvalidSnapshotException 요청의 문제와 후보 관계가 올바르지 않은 경우
     */
    public InteractionDecisionResponse decide(InteractionDecisionRequest request) {
        InteractionRequestValidator.validate(request);
        GenericRouteKind route = router.routeGeneric(request.site().host(), request.site().pathPattern());

        if (route == GenericRouteKind.STATIC_POLICY_PRESENT) {
            return InteractionDecisionResponse.staticPolicyPresent(
                request.snapshotId()
            );
        }
        if (route == GenericRouteKind.POLICY_UNAVAILABLE) {
            return InteractionDecisionResponse.policyUnavailable(
                request.snapshotId()
            );
        }
        if (!selection.enabled() || provider.isEmpty()) {
            return InteractionDecisionResponse.llmUnavailable(
                request.snapshotId()
            );
        }

        try {
            Projection projection = projector.project(request);
            Resolution providerResolution = provider.orElseThrow().decide(projection.batch());
            InteractionResolutionValidator.validateProjected(projection.batch(), providerResolution);
            Resolution resolution = projection.restore(providerResolution);
            InteractionResolutionValidator.validate(request, resolution);
            return InteractionDecisionResponse.complete(request.snapshotId(), responseDecisions(request, resolution));
        }
        catch (ResolverException exception) {
            return InteractionDecisionResponse.llmUnavailable(request.snapshotId());
        }
    }

    private static List<InteractionDecisionResponse.Decision> responseDecisions(
        InteractionDecisionRequest request,
        Resolution resolution
    ) {
        Map<String, Result> byId = new HashMap<>();
        for (Result result : resolution.results()) {
            byId.put(result.decisionId(), result);
        }
        return request.decisions().stream().map(decision -> {
            Result result = byId.get(
                decision.decisionId()
            );
            if (result instanceof Selected selected) {
                return InteractionDecisionResponse.Decision.selected(
                    decision.decisionId(),
                    decision.role(),
                    selected.candidateId()
                );
            }
            return InteractionDecisionResponse.Decision.abstained(
                decision.decisionId(),
                decision.role()
            );
        }).toList();
    }
}
