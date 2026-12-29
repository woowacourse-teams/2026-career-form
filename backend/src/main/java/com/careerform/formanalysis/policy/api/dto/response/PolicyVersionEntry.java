package com.careerform.formanalysis.policy.api.dto.response;

/** 회사 하나의 시드 활성 버전과 DB가 서비스 중인 버전. */
public record PolicyVersionEntry(
    String companyKey,
    String host,
    long seedActiveVersion,
    Long activeVersion,
    boolean inSync
) {}
