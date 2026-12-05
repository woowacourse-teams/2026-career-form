package com.careerform.formanalysis.adapter;

import com.careerform.formanalysis.adapter.field.application.resolver.FieldMappingResolver;
import com.careerform.formanalysis.adapter.field.application.resolver.GreetingFieldMappingResolver;
import com.careerform.formanalysis.adapter.field.application.resolver.StoredPolicyFieldMappingResolver;
import com.careerform.formanalysis.adapter.preparation.application.resolver.GreetingPreparationResolver;
import com.careerform.formanalysis.adapter.preparation.application.resolver.PreparationResolver;
import com.careerform.formanalysis.adapter.preparation.application.resolver.StoredPolicyPreparationResolver;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy;

/** 회사 정책에 맞는 resolver를 만든다. 회사가 늘면 여기에서 고른다. */
public final class CompanyResolverFactory {

    private CompanyResolverFactory() {
    }

    public static PreparationResolver actionResolver(CompanyFormPolicy policy) {
        if (policy.greeting()) {
            return new GreetingPreparationResolver();
        }
        return new StoredPolicyPreparationResolver(policy);
    }

    public static FieldMappingResolver fieldResolver(CompanyFormPolicy policy) {
        if (policy.greeting()) {
            return new GreetingFieldMappingResolver(policy);
        }
        return new StoredPolicyFieldMappingResolver(policy, policy.hplace());
    }
}
