package com.careerform.formanalysis.adapter.preparation.application.mapper;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest;
import com.careerform.formanalysis.adapter.preparation.api.dto.response.PreparationAnalysisResponse.AddRepeatableGroupPlan;
import com.careerform.formanalysis.adapter.preparation.api.dto.response.PreparationAnalysisResponse.Command;
import com.careerform.formanalysis.adapter.preparation.api.dto.response.PreparationAnalysisResponse.ExpectedEffect;
import com.careerform.formanalysis.adapter.preparation.api.dto.response.PreparationAnalysisResponse.PreparationPlan;
import com.careerform.formanalysis.adapter.preparation.api.dto.response.PreparationAnalysisResponse.RevealSectionPlan;
import com.careerform.formanalysis.adapter.preparation.api.dto.response.PreparationAnalysisResponse.SearchAddressPlan;
import com.careerform.formanalysis.adapter.preparation.api.dto.response.PreparationAnalysisResponse.SelectOptionToRevealPlan;
import com.careerform.formanalysis.adapter.preparation.application.resolver.PreparationResolver.AddAction;
import com.careerform.formanalysis.adapter.preparation.application.resolver.PreparationResolver.NoAction;
import com.careerform.formanalysis.adapter.preparation.application.resolver.PreparationResolver.Resolution;
import com.careerform.formanalysis.adapter.preparation.application.resolver.PreparationResolver.Result;
import com.careerform.formanalysis.adapter.preparation.application.resolver.PreparationResolver.RevealAction;
import com.careerform.formanalysis.adapter.preparation.application.resolver.PreparationResolver.SearchAddressAction;
import com.careerform.formanalysis.adapter.preparation.application.resolver.PreparationResolver.SelectOptionAction;

/** 답을 요청의 후보 순서대로 실행 계획으로 옮긴다. */
public final class PreparationPlanMapper {

    private PreparationPlanMapper() {
    }

    public static List<PreparationPlan> inRequestOrder(
        PreparationAnalysisRequest request,
        Resolution resolution,
        boolean addressSearch
    ) {
        Map<String, Result> byCandidate = new HashMap<>();
        for (Result result : resolution.results()) {
            byCandidate.put(result.candidateId(), result);
        }
        return request.actionCandidateIdsInTraversalOrder().stream()
            .map(byCandidate::get)
            .filter(result -> !(result instanceof NoAction))
            .filter(result -> addressSearch || !(result instanceof SearchAddressAction))
            .map(PreparationPlanMapper::toPlan)
            .toList();
    }

    private static PreparationPlan toPlan(Result result) {
        if (result instanceof RevealAction reveal) {
            return new RevealSectionPlan(
                reveal.candidateId(),
                Command.REVEAL_SECTION,
                ExpectedEffect.TARGET_VISIBLE,
                reveal.targetSectionId()
            );
        }
        if (result instanceof SelectOptionAction select) {
            return SelectOptionToRevealPlan.of(
                select.candidateId(), Command.SELECT_OPTION_TO_REVEAL,
                ExpectedEffect.TARGET_FIELDS_VISIBLE, select.profileFieldKey(),
                select.optionDisplayName(),
                select.targetSectionId(), select.expectedFieldNames(),
                select.selectableProfileValues(), select.revealedFieldBindings());
        }
        if (result instanceof SearchAddressAction search) {
            return SearchAddressPlan.of(search.candidateId(),
                Command.SEARCH_ADDRESS, ExpectedEffect.ADDRESS_SELECTED);
        }
        AddAction add = (AddAction) result;
        return new AddRepeatableGroupPlan(
            add.candidateId(),
            Command.ADD_REPEATABLE_GROUP,
            ExpectedEffect.GROUP_COUNT_INCREMENT,
            add.expectedFieldNames()
        );
    }
}
