package com.careerform.formanalysis.infrastructure.persistence.mongo;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.bson.Document;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Component;

import com.careerform.formanalysis.application.port.policy.ExecutionPolicySource;
import com.careerform.formanalysis.domain.SupportedProfileFields;
import com.careerform.formanalysis.domain.companypolicy.HplaceApplicantSite;
import com.careerform.formanalysis.application.port.routing.GreetingDomainEvidence;
import com.careerform.formanalysis.domain.companypolicy.ExecutionPolicy;

@Component
public final class ExecutionPolicyLookup implements ExecutionPolicySource {
    private final MongoHplacePolicyProvider hplace;
    private final FormAnalysisCompanyMongoRepository companies;
    private final FormAnalysisPolicyMongoRepository policies;
    private final GreetingDomainEvidence domains;
    private final MongoGreetingPolicyProvider greeting;
    private final MongoTemplate mongo;

    public ExecutionPolicyLookup(
        FormAnalysisCompanyMongoRepository companies,
        FormAnalysisPolicyMongoRepository policies,
        GreetingDomainEvidence domains,
        MongoGreetingPolicyProvider greeting,
        MongoTemplate mongo
    ) {
        this(companies, policies, domains, greeting, mongo,
            new MongoHplacePolicyProvider(policies, new SupportedProfileFields(), 4));
    }

    @Autowired
    public ExecutionPolicyLookup(
        FormAnalysisCompanyMongoRepository companies,
        FormAnalysisPolicyMongoRepository policies,
        GreetingDomainEvidence domains,
        MongoGreetingPolicyProvider greeting,
        MongoTemplate mongo,
        MongoHplacePolicyProvider hplace
    ) {
        this.hplace = hplace;
        this.mongo = mongo;
        this.companies = companies;
        this.policies = policies;
        this.domains = domains;
        this.greeting = greeting;
    }

    @Override
    public ExecutionPolicy find(String host, String path) {
        ExecutionPolicy policy = findSite(host, path);
        Document provider = mongo.findById("address-provider-v1", Document.class, "execution_provider_policies");
        if (provider == null) return policy;
        @SuppressWarnings("unchecked")
        Map<String,Object> data = (Map<String,Object>) provider.get("policy");
        if (policy == null) policy = new ExecutionPolicy(1, List.of(), List.of(), null, null, null);
        return policy.withProvider(data);
    }

    private ExecutionPolicy findSite(String host, String path) {
        Optional<FormAnalysisCompanyDocument> company = companies.findByHost(host.toLowerCase(Locale.ROOT));
        if (company.isPresent()) {
            return company.filter(c -> c.pathPrefixes() != null && c.pathPrefixes().stream().anyMatch(path::startsWith))
                .flatMap(c -> policies.findByCompanyKeyAndVersion(c.companyKey(), c.activePolicyVersion()))
                .map(FormAnalysisPolicyDocument::executionPolicy).orElse(null);
        }
        if (HplaceApplicantSite.matches(host, path)) {
            return HplaceApplicantSite.DETAIL_PATH.equals(path)
                ? hplace.executionPolicy() : null;
        }
        return switch (domains.classify(host, path)) {
            case POSITIVE -> greeting.executionPolicy();
            case NO_POSITIVE_EVIDENCE -> null;
            case RETRYABLE_FAILURE -> throw new IllegalStateException("Site policy classification unavailable");
        };
    }
}
