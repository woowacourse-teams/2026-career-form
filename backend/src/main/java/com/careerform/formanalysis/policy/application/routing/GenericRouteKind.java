package com.careerform.formanalysis.policy.application.routing;

/** 범용 분석 요청을 받을 수 있는지의 종류. */
public enum GenericRouteKind {
    GENERIC,
    STATIC_POLICY_PRESENT,
    POLICY_UNAVAILABLE
}
