package com.careerform.quality.domain.review;

/** 적용 중인 정책의 세대와 결정 버전. 메모리 사본이 무엇을 다시 읽을지 고를 때 쓴다. */
public record PolicyVersion(String siteId, long generation, long version) {

    public static PolicyVersion of(String siteId, long generation, long version) {
        return new PolicyVersion(siteId, generation, version);
    }

    public static PolicyVersion from(SitePolicy policy) {
        return new PolicyVersion(policy.siteId(), policy.generation(), policy.version());
    }
}
