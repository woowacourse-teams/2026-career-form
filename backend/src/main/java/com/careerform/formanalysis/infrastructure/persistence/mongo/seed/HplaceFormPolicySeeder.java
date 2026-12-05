package com.careerform.formanalysis.infrastructure.persistence.mongo.seed;

import java.util.List;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.infrastructure.persistence.mongo.FormAnalysisPolicyDocument;
import com.careerform.formanalysis.infrastructure.persistence.mongo.FormAnalysisPolicyMongoRepository;
import com.careerform.formanalysis.infrastructure.persistence.mongo.factory.HplaceCompanyFormPolicyFactory;

/**
 * Insert-only bootstrap of the Hplace policy documents (legacy v3, native v4 and v5) in every
 * deployed profile, like {@link StartupPolicySeeder}. Existing versions are never modified:
 * a changed policy ships as a new version, and the active-version pointer
 * ({@code careerform.hplace.active-policy-version}) is raised by a person after the matching
 * extension build is installed.
 */
@Component
@Profile({"local", "dev", "staging", "prod"})
@RequiredArgsConstructor
public final class HplaceFormPolicySeeder implements ApplicationRunner {
    static final String[] PROFILES = {"local", "dev", "staging", "prod"};

    private final FormAnalysisPolicyMongoRepository policies;

    @Override
    public void run(ApplicationArguments arguments) {
        List<FormAnalysisPolicyDocument> documents =
            List.of(HplaceCompanyFormPolicyFactory.create(), HplaceCompanyFormPolicyFactory.createNative(),
                HplaceCompanyFormPolicyFactory.createNativeV5());
        for (FormAnalysisPolicyDocument document : documents) {
            if (policies.findByCompanyKeyAndVersion(document.companyKey(), document.version()).isEmpty()) {
                try {
                    policies.insert(document);
                } catch (DuplicateKeyException concurrentInsert) {
                    if (policies.findByCompanyKeyAndVersion(document.companyKey(), document.version()).isEmpty()) {
                        throw concurrentInsert;
                    }
                }
            }
        }
    }
}
