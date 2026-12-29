package com.careerform.formanalysis.policy.application.port;

import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider.LookupResult;

/** 커리어링크 플랫폼 지원서 정책. 저장 정책과 따로 둔다. */
public interface CareerlinkPolicyProvider {

    LookupResult find();
}
