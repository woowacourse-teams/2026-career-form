package com.careerform.formanalysis.application.policyresolver;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.careerform.formanalysis.api.dto.request.PreparationAnalysisRequest;
import com.careerform.formanalysis.api.dto.request.PreparationAnalysisRequest.ActionCandidate;
import com.careerform.formanalysis.api.dto.request.PreparationAnalysisRequest.FormControl;
import com.careerform.formanalysis.api.dto.request.PreparationAnalysisRequest.FormElement;
import com.careerform.formanalysis.application.port.ActionResolver;
import com.careerform.formanalysis.domain.companypolicy.CompanyFormPolicy;
import com.careerform.formanalysis.domain.companypolicy.CompanyFormPolicy.ActionKind;
import com.careerform.formanalysis.domain.companypolicy.CompanyFormPolicy.ActionRule;
import com.careerform.formanalysis.domain.companypolicy.CompanyFormPolicy.ActionStructure;
import com.careerform.formanalysis.domain.companypolicy.PolicyStructuralMetadata;
import com.careerform.formanalysis.domain.companypolicy.SectionContract;
import com.careerform.formanalysis.domain.companypolicy.StagedAddressContract;

public final class StoredPolicyActionResolver implements ActionResolver {

    private final Map<String, ActionRule> rules;
    private final Map<String, ActionStructure> structures;

    public StoredPolicyActionResolver(CompanyFormPolicy policy) {
        rules = policy.actionRules().stream()
            .flatMap(rule -> rule.structuralNames().stream().map(name -> Map.entry(name, rule)))
            .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));
        structures = Stream.concat(Stream.concat(policy.preparationFingerprint().actionStructures().stream(),
                StagedAddressContract.actions(policy).stream()),
            policy.sectionContracts().stream().filter(SectionContract::enabled).flatMap(c -> c.actions().stream()))
            .flatMap(structure -> structure.structuralNames().stream().map(name -> Map.entry(name, structure)))
            .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    @Override
    public Resolution resolve(PreparationAnalysisRequest request) {
        List<Result> results = request.actionCandidatesInTraversalOrder().stream()
            .map(this::toResult)
            .toList();
        return new Resolution(request.schemaVersion(), request.snapshotId(), results);
    }

    private Result toResult(ActionCandidate candidate) {
        ActionRule rule = findRule(candidate);
        if (rule == null || !actionable(candidate) || !matchesStructure(candidate)) {
            return new NoAction(candidate.candidateId());
        }
        if (rule.kind() == ActionKind.CHOOSE_RADIO && !rule.optionDisplayName().equals(candidate.displayName())) {
            return new NoAction(candidate.candidateId());
        }
        return switch (rule.kind()) {
            case SEARCH_ADDRESS -> new SearchAddressAction(candidate.candidateId());
            case REVEAL -> new RevealAction(candidate.candidateId(), rule.targetSectionId());
            case ADD -> new AddAction(candidate.candidateId(), rule.expectedFieldNames());
            case SELECT_OPTION, CHOOSE_RADIO -> selectOption(candidate, rule);
        };
    }

    /** DOM 이름으로 못 찾으면 행 번호 같은 접미사를 뗀 이름으로 다시 찾는다. */
    private ActionRule findRule(ActionCandidate candidate) {
        ActionRule rule = PolicyStructuralMetadata.find(
            rules, candidate.domId(), candidate.domName(), candidate.displayName());
        if (rule != null || candidate.domName() == null) {
            return rule;
        }
        String baseName = PolicyStructuralMetadata.baseName(candidate.domName());
        return rules.entrySet().stream()
            .filter(entry -> PolicyStructuralMetadata.baseName(entry.getKey()).equals(baseName))
            .map(Map.Entry::getValue)
            .findFirst()
            .orElse(null);
    }

    private boolean matchesStructure(ActionCandidate candidate) {
        ActionStructure structure = PolicyStructuralMetadata.find(
            structures, candidate.domId(), candidate.domName(), candidate.displayName());
        return structure != null && structure.matches(candidate);
    }

    /** 누를 수 있는 버튼, 선택칸, 라디오만 동작 대상이다. */
    private static boolean actionable(ActionCandidate candidate) {
        return supportedKind(candidate.element(), candidate.control()) && candidate.operable();
    }

    private static boolean supportedKind(FormElement element, FormControl control) {
        return switch (element) {
            case BUTTON -> control == FormControl.BUTTON;
            case INPUT -> control == FormControl.BUTTON || control == FormControl.RADIO;
            case SELECT -> control == FormControl.SELECT;
            default -> false;
        };
    }

    private static SelectOptionAction selectOption(ActionCandidate candidate, ActionRule rule) {
        return new SelectOptionAction(
            candidate.candidateId(), rule.profileFieldKey(), rule.optionDisplayName(), rule.targetSectionId(),
            rule.expectedFieldNames(), rule.selectableProfileValues(), rule.revealedFieldBindings());
    }
}
