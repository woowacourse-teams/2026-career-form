package com.careerform.formanalysis.adapter.field.application.resolver;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.FieldCandidate;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.Item;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.Section;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest;
import com.careerform.formanalysis.common.domain.match.Match;
import com.careerform.formanalysis.common.domain.match.NoMatch;
import com.careerform.formanalysis.common.domain.match.Result;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.FieldRule;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy;
import com.careerform.formanalysis.policy.domain.SectionContract;

public final class StoredPolicyFieldMappingResolver implements FieldMappingResolver {

    private final ExactDomNameFieldMatcher exactMatcher;
    private final StructuralFieldMatcher structuralMatcher;
    private final boolean exactTopLevelDomName;
    private final List<SectionContract> sectionContracts;

    public StoredPolicyFieldMappingResolver(CompanyFormPolicy policy) {
        this(policy, false);
    }

    public StoredPolicyFieldMappingResolver(CompanyFormPolicy policy, boolean exactTopLevelDomName) {
        this.exactTopLevelDomName = exactTopLevelDomName;
        this.sectionContracts = policy.sectionContracts();
        List<FieldRule> constrainedRules = policy.fieldRules().stream()
            .filter(rule -> rule.requiredDomName() != null || rule.requiredItemGroupId() != null)
            .toList();
        Map<String, FieldRule> unconstrainedRules = policy.fieldRules().stream()
            .filter(rule -> rule.requiredDomName() == null && rule.requiredItemGroupId() == null)
            .collect(Collectors.toUnmodifiableMap(FieldRule::structuralName, Function.identity()));
        this.exactMatcher = new ExactDomNameFieldMatcher(constrainedRules);
        this.structuralMatcher = new StructuralFieldMatcher(constrainedRules, unconstrainedRules);
    }

    @Override
    public Resolution resolve(FieldsAnalysisRequest request) {
        List<Result> results = new ArrayList<>();
        for (Section section : request.sections()) {
            Optional<SectionContract> contract = contractOf(section);
            section.fields().forEach(candidate -> results.add(match(candidate, null, false, contract)));
            if (section.items() == null) {
                continue;
            }
            for (Item item : section.items()) {
                item.fields().forEach(candidate -> results.add(match(candidate, item.itemGroupId(), true, contract)));
            }
        }
        return new Resolution(request.schemaVersion(), request.snapshotId(), List.copyOf(results));
    }

    private Optional<SectionContract> contractOf(Section section) {
        return sectionContracts.stream()
            .filter(contract -> contract.sectionId().equals(section.sectionId()))
            .findFirst();
    }

    /** 계약이 있는 섹션(native)은 계약이 켜져 있고 후보가 살아 있어야 하며, 정확 이름 방식을 쓰지 않는다. */
    private Result match(
        FieldCandidate candidate,
        String itemGroupId,
        boolean insideRepeatableItem,
        Optional<SectionContract> contract
    ) {
        boolean disabledSection = contract.isPresent() && !contract.get().enabled();
        boolean inertNativeCandidate = contract.isPresent() && Boolean.TRUE.equals(candidate.inert());
        if (disabledSection || inertNativeCandidate) {
            return new NoMatch(candidate.candidateId());
        }
        Optional<FieldRule> rule = exactTopLevelDomName && contract.isEmpty()
            ? exactMatcher.find(candidate, insideRepeatableItem)
            : structuralMatcher.find(candidate, itemGroupId);
        return rule.filter(found -> found.fits(candidate))
            .<Result>map(found -> Match.of(candidate.candidateId(), found.valueBinding(), found.allowReadonlyWrite()))
            .orElseGet(() -> new NoMatch(candidate.candidateId()));
    }
}
