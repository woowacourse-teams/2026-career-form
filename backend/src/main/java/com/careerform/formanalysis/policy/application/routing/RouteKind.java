package com.careerform.formanalysis.policy.application.routing;

/** 분석 요청을 어느 경로로 처리할지의 종류. */
public enum RouteKind {
    GENERIC,
    ADAPTER,
    STRUCTURE_MISMATCH,
    POLICY_UNAVAILABLE
}
