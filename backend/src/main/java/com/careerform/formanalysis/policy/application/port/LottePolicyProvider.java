package com.careerform.formanalysis.policy.application.port;

import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider.LookupResult;

/** 롯데그룹 통합 채용 지원서 정책. 저장 정책과 따로 둔다. */
public interface LottePolicyProvider {

    LookupResult find();
}
