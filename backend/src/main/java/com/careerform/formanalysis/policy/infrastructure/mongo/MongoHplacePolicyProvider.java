package com.careerform.formanalysis.policy.infrastructure.mongo;

import java.util.Optional;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider.Available;
import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider.LookupResult;
import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider.Unavailable;
import com.careerform.formanalysis.policy.application.port.HplacePolicyProvider;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy;
import com.careerform.formanalysis.policy.domain.ExecutionPolicy;
import com.careerform.formanalysis.policy.infrastructure.mongo.factory.HplaceV1CompanyFormPolicyFactory;

@Component
public final class MongoHplacePolicyProvider implements HplacePolicyProvider {

    private static final String POLICY_KEY = "hplace";
    private static final Logger log = LoggerFactory.getLogger(MongoHplacePolicyProvider.class);

    private final FormAnalysisPolicyMongoRepository policies;
    private final ProfileFields profileFields;
    private final long activeVersion;
    private final LookupResult v1ResumeForm;

    public MongoHplacePolicyProvider(
        FormAnalysisPolicyMongoRepository policies,
        ProfileFields profileFields,
        @Value("${careerform.hplace.active-policy-version:4}") long activeVersion
    ) {
        this.policies = policies;
        this.profileFields = profileFields;
        this.activeVersion = activeVersion;
        this.v1ResumeForm = new Available(HplaceV1CompanyFormPolicyFactory.create(profileFields::contains));
    }

    @Override
    public LookupResult findV1ResumeForm() {
        return v1ResumeForm;
    }

    public ExecutionPolicy executionPolicy() {
        LookupResult result = find();
        if (result instanceof Available available) {
            return available.policy().executionPolicy();
        }
        throw new IllegalStateException("Hplace execution policy unavailable");
    }

    @Override
    public LookupResult find() {
        if (activeVersion < 1) {
            return new Unavailable();
        }
        long startedAt = System.nanoTime();
        try {
            Optional<FormAnalysisPolicyDocument> documentLookup =
                policies.findByCompanyKeyAndVersion(POLICY_KEY, activeVersion);
            // Only an absent v4 document permits the validated legacy contract.
            // Invalid documents and failed lookups must remain unavailable.
            long selectedVersion = activeVersion;
            if (activeVersion == 4 && documentLookup.isEmpty()) {
                documentLookup = policies.findByCompanyKeyAndVersion(POLICY_KEY, 3);
                selectedVersion = 3;
            }
            final long expectedVersion = selectedVersion;
            LookupResult result = documentLookup
                .filter(document -> POLICY_KEY.equals(document.companyKey())
                    && document.version() == expectedVersion
                    && (expectedVersion < 4 || document.executionPolicy() != null && !document.sectionContracts().isEmpty()))
                .<LookupResult>map(document -> new Available(CompanyFormPolicy.create(
                    document.companyKey(),
                    document.version(),
                    document.preparationFingerprint(),
                    document.fieldsFingerprint(),
                    document.actionRules(),
                    document.fieldRules(), document.sectionContracts(), document.executionPolicy(),
                    profileFields::contains
                )))
                .orElseGet(Unavailable::new);
            log.info("DB_RESULT operation=hplace-policy-lookup outcome=success durationMs={}",
                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt));
            return result;
        }
        catch (RuntimeException exception) {
            log.warn("DB_RESULT operation=hplace-policy-lookup outcome=failure failure={} durationMs={}",
                exception.getClass().getSimpleName(),
                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt));
            return new Unavailable();
        }
    }
}
