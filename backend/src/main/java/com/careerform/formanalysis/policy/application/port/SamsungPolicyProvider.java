package com.careerform.formanalysis.policy.application.port;

import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider.LookupResult;

/** 삼성 채용 사이트 지원서 정책. 저장 정책과 따로 둔다. */
public interface SamsungPolicyProvider {

    LookupResult find();
}
