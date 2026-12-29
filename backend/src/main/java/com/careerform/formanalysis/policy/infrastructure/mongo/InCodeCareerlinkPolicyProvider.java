package com.careerform.formanalysis.policy.infrastructure.mongo;

import org.springframework.stereotype.Component;

import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.policy.application.port.CareerlinkPolicyProvider;
import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider.Available;
import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider.LookupResult;
import com.careerform.formanalysis.policy.infrastructure.mongo.factory.CareerlinkCompanyFormPolicyFactory;

/** 코드 안 커리어링크 정책을 시작할 때 한 번 만들어 돌려준다. DB를 읽지 않는다. */
@Component
public final class InCodeCareerlinkPolicyProvider implements CareerlinkPolicyProvider {

    private final LookupResult policy;

    public InCodeCareerlinkPolicyProvider(ProfileFields profileFields) {
        this.policy = new Available(CareerlinkCompanyFormPolicyFactory.create(profileFields::contains));
    }

    @Override
    public LookupResult find() {
        return policy;
    }
}
