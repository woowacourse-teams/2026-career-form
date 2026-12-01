package com.careerform.formanalysis.infrastructure.persistence.mongo;

import java.util.List;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.api.dto.response.PolicyVersionEntry;
import com.careerform.formanalysis.application.port.policy.PolicyVersionSource;
import com.careerform.formanalysis.infrastructure.persistence.mongo.seed.StartupPolicySeed;

/** Pairs each company's seed active version (deployed commit) with the version the database serves. */
@Component
@RequiredArgsConstructor
public final class PolicyVersionReport implements PolicyVersionSource {
    private final StartupPolicySeed seed;
    private final FormAnalysisCompanyMongoRepository companies;

    @Override
    public List<PolicyVersionEntry> entries() {
        return seed.companies().stream().map(c -> {
            Long active = companies.findByCompanyKey(c.companyKey())
                .map(FormAnalysisCompanyDocument::activePolicyVersion).orElse(null);
            return new PolicyVersionEntry(c.companyKey(), c.host(), c.activePolicyVersion(), active,
                active != null && active == c.activePolicyVersion());
        }).toList();
    }
}
