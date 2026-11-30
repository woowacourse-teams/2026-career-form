package com.careerform.formanalysis.repository;

import com.careerform.formanalysis.repository.CompanyFormPolicyProvider.LookupResult;
import com.careerform.formanalysis.repository.CompanyFormPolicyProvider.Unavailable;

public interface HplacePolicyProvider {

    public LookupResult find();

    /**
     * Policy for the v1 applicant app resume form, kept apart from the stored MRS2 documents.
     * Providers without one keep the page closed.
     */
    public default LookupResult findV1ResumeForm() {
        return Unavailable.of();
    }
}
