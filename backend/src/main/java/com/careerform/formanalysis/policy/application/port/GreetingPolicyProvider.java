package com.careerform.formanalysis.policy.application.port;

import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider.LookupResult;

public interface GreetingPolicyProvider {

    LookupResult find();
}
