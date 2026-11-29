package com.careerform.formanalysis.infrastructure.persistence.mongo;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.dao.DuplicateKeyException;

// Legacy seed fixture; runtime initialization is handled by StartupPolicySeeder.
final class LocalGreetingFormPolicySeeder implements ApplicationRunner {

    private final FormAnalysisPolicyMongoRepository policies;

    private final FormAnalysisCompanyMongoRepository companies;

    @Autowired
    LocalGreetingFormPolicySeeder(FormAnalysisCompanyMongoRepository companies, FormAnalysisPolicyMongoRepository policies) {
        this.policies = policies;
        this.companies = companies;
    }

    LocalGreetingFormPolicySeeder(FormAnalysisPolicyMongoRepository policies) {
        this(null, policies);
    }

    @Override
    public void run(ApplicationArguments arguments) {
        var policy = GreetingCompanyFormPolicyFactory.create();
        if (!policies.existsById(policy.id()) && policies.findByCompanyKeyAndVersion(policy.companyKey(), policy.version()).isEmpty()) {
            try { policies.insert(policy); } catch (DuplicateKeyException ignored) { /* preserve existing */ }
        }
        if (companies != null && companies.findByCompanyKey("greeting").isEmpty()) {
            try {
                companies.insert(new FormAnalysisCompanyDocument("greeting-platform", "greeting", "greetinghr.com", List.of(),
                    policy.version()));
            }
            catch (DuplicateKeyException ignored) { /* preserve existing */ }
        }
    }
}
