package com.careerform.formanalysis.adapter.field.application.resolver;

import java.util.List;
import java.util.Optional;

import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.FieldCandidate;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.FieldRule;

/** DOM 이름이 정확히 같은 최상위 칸만 규칙에 맞춘다. */
public final class ExactDomNameFieldMatcher {

    private final List<FieldRule> constrainedRules;

    public ExactDomNameFieldMatcher(List<FieldRule> constrainedRules) {
        this.constrainedRules = constrainedRules;
    }

    public Optional<FieldRule> find(FieldCandidate candidate, boolean insideRepeatableItem) {
        if (insideRepeatableItem || candidate.domName() == null) {
            return Optional.empty();
        }
        List<FieldRule> matches = constrainedRules.stream()
            .filter(rule -> candidate.domName().equals(rule.structuralName()))
            .filter(rule -> candidate.domName().equals(rule.requiredDomName()))
            .filter(rule -> rule.requiredItemGroupId() == null)
            .toList();
        return matches.size() == 1 ? Optional.of(matches.getFirst()) : Optional.empty();
    }
}
