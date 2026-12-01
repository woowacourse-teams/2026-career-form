package com.careerform.formanalysis.application.port.policy;

import com.careerform.formanalysis.domain.companypolicy.ExecutionPolicy;

/** 사이트에서 입력할 때 따를 실행 정책을 찾는다. 없으면 null이다. */
public interface ExecutionPolicySource {

    public ExecutionPolicy find(String host, String pathPattern);
}
