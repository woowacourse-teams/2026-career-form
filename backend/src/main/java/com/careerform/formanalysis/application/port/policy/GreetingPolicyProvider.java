package com.careerform.formanalysis.application.port.policy;

import com.careerform.formanalysis.application.port.policy.CompanyFormPolicyProvider.LookupResult;

public interface GreetingPolicyProvider {

    public LookupResult find();
}
