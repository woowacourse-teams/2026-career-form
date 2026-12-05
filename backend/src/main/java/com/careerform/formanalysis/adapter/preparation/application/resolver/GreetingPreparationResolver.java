package com.careerform.formanalysis.adapter.preparation.application.resolver;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest.ActionCandidate;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest.FormControl;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest.FormElement;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest;
import com.careerform.formanalysis.common.domain.match.Result;

public final class GreetingPreparationResolver implements PreparationResolver {

    private static final Set<String> ADD_IDS = Set.of(
        "greeting:add:universities", "greeting:add:graduateSchools", "greeting:add:workExperiences",
        "greeting:add:certifiedLanguageTests", "greeting:add:foreignLanguageProficiencies", "greeting:add:certificatesLicenses",
        "greeting:add:projects");

    private static final String ADDRESS_SEARCH_ID = "greeting:search:address";

    private static final Pattern MAJOR_ADD = Pattern.compile(
        "^greeting:add:(?:graduateSchools|universities):(0|[1-9][0-9]{0,2}):majors$");

    @Override
    public Resolution resolve(PreparationAnalysisRequest request) {
        List<ActionCandidate> candidates = request.actionCandidatesInTraversalOrder();
        Map<String, Long> eligibleCounts = candidates.stream()
            .filter(GreetingPreparationResolver::eligible)
            .collect(Collectors.groupingBy(ActionCandidate::domId, Collectors.counting()));
        List<Result> results = candidates.stream()
            .map(candidate -> toResult(candidate, eligibleCounts))
            .toList();
        return new Resolution(request.schemaVersion(), request.snapshotId(), results);
    }

    /** 같은 DOM id의 누를 수 있는 버튼이 하나일 때만 누른다. */
    private static Result toResult(ActionCandidate candidate, Map<String, Long> eligibleCounts) {
        if (!eligible(candidate) || eligibleCounts.get(candidate.domId()) != 1) {
            return new NoAction(candidate.candidateId());
        }
        if (ADDRESS_SEARCH_ID.equals(candidate.domId())) {
            return new SearchAddressAction(candidate.candidateId());
        }
        return new AddAction(candidate.candidateId());
    }

    private static boolean eligible(ActionCandidate candidate) {
        return candidate.domId() != null
            && supportedAddId(candidate.domId())
            && candidate.element() == FormElement.BUTTON
            && candidate.control() == FormControl.BUTTON
            && candidate.operable();
    }

    private static boolean supportedAddId(String domId) {
        if (ADD_IDS.contains(domId) || ADDRESS_SEARCH_ID.equals(domId)) {
            return true;
        }
        Matcher majorAdd = MAJOR_ADD.matcher(domId);
        return majorAdd.matches() && Integer.parseInt(majorAdd.group(1)) <= 127;
    }
}
