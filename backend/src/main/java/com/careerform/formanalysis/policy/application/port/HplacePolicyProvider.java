package com.careerform.formanalysis.policy.application.port;

import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider.LookupResult;
import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider.Unavailable;

public interface HplacePolicyProvider {

    LookupResult find();

    /**
     * Policy for the v1 applicant app resume form, kept apart from the stored MRS2 documents.
     * Providers without one keep the page closed.
     */
    default LookupResult findV1ResumeForm() {
        return Unavailable.of();
    }
}
