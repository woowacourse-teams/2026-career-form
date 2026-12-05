package com.careerform.formanalysis.application.policyresolver;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.careerform.formanalysis.api.dto.request.FieldsAnalysisRequest.FieldCandidate;
import com.careerform.formanalysis.domain.companypolicy.CompanyFormPolicy.FieldRule;
import com.careerform.formanalysis.domain.companypolicy.PolicyStructuralMetadata;

/** 조건이 붙은 규칙을 먼저 보고, 없으면 DOM 식별자와 접미사를 뗀 이름으로 찾는다. */
public final class StructuralFieldMatcher {

    private final List<FieldRule> constrainedRules;
    private final Map<String, FieldRule> unconstrainedRules;

    public StructuralFieldMatcher(List<FieldRule> constrainedRules, Map<String, FieldRule> unconstrainedRules) {
        this.constrainedRules = constrainedRules;
        this.unconstrainedRules = unconstrainedRules;
    }

    public Optional<FieldRule> find(FieldCandidate candidate, String itemGroupId) {
        Optional<FieldRule> constrained = constrainedRule(candidate, itemGroupId);
        if (constrained.isPresent()) {
            return constrained;
        }
        // 조건 규칙이 있는 이름인데 조건이 맞지 않으면 조건 없는 규칙으로 넘어가지 않는다.
        if (namedByConstrainedRule(candidate)) {
            return Optional.empty();
        }
        return unconstrainedRule(candidate);
    }

    private Optional<FieldRule> constrainedRule(FieldCandidate candidate, String itemGroupId) {
        String baseDomId = PolicyStructuralMetadata.baseName(candidate.domId());
        List<FieldRule> matches = constrainedRules.stream()
            .filter(rule -> rule.structuralName().equals(baseDomId))
            .filter(rule -> rule.requiredDomName() == null || rule.requiredDomName().equals(candidate.domName()))
            .filter(rule -> rule.requiredItemGroupId() == null || rule.requiredItemGroupId().equals(itemGroupId))
            .toList();
        return matches.size() == 1 ? Optional.of(matches.getFirst()) : Optional.empty();
    }

    private boolean namedByConstrainedRule(FieldCandidate candidate) {
        String baseDomId = PolicyStructuralMetadata.baseName(candidate.domId());
        return constrainedRules.stream().anyMatch(rule -> rule.structuralName().equals(baseDomId)
            || rule.requiredDomName() != null && rule.requiredDomName().equals(candidate.domName()));
    }

    private Optional<FieldRule> unconstrainedRule(FieldCandidate candidate) {
        FieldRule rule = PolicyStructuralMetadata.find(
            unconstrainedRules, candidate.domId(), candidate.domName(), null);
        if (rule != null) {
            return Optional.of(rule);
        }
        String structuralName = candidate.domName() != null ? candidate.domName() : candidate.domId();
        if (structuralName == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(unconstrainedRules.get(PolicyStructuralMetadata.baseName(structuralName)));
    }
}
