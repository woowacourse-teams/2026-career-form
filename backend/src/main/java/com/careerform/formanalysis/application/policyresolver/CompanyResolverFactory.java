package com.careerform.formanalysis.application.policyresolver;

import com.careerform.formanalysis.application.port.ActionResolver;
import com.careerform.formanalysis.application.port.FieldMappingResolver;
import com.careerform.formanalysis.domain.companypolicy.CompanyFormPolicy;

/** 회사 정책에 맞는 resolver를 만든다. 회사가 늘면 여기에서 고른다. */
public final class CompanyResolverFactory {

    private CompanyResolverFactory() {
    }

    public static ActionResolver actionResolver(CompanyFormPolicy policy) {
        if (policy.greeting()) {
            return new GreetingActionResolver();
        }
        return new StoredPolicyActionResolver(policy);
    }

    public static FieldMappingResolver fieldResolver(CompanyFormPolicy policy) {
        if (policy.greeting()) {
            return new GreetingFieldMappingResolver(policy);
        }
        return new StoredPolicyFieldMappingResolver(policy, policy.hplace());
    }
}
