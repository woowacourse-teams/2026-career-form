package com.careerform.formanalysis.policy.infrastructure.mongo;

import org.springframework.stereotype.Component;

import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider.Available;
import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider.LookupResult;
import com.careerform.formanalysis.policy.application.port.LottePolicyProvider;
import com.careerform.formanalysis.policy.infrastructure.mongo.factory.LotteCompanyFormPolicyFactory;

/** 코드 안 롯데 정책을 시작할 때 한 번 만들어 돌려준다. DB를 읽지 않는다. */
@Component
public final class InCodeLottePolicyProvider implements LottePolicyProvider {

    private final LookupResult policy;

    public InCodeLottePolicyProvider(ProfileFields profileFields) {
        this.policy = new Available(LotteCompanyFormPolicyFactory.create(profileFields::contains));
    }

    @Override
    public LookupResult find() {
        return policy;
    }
}
