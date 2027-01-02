package com.careerform.quality.domain.review;

/**
 * 정책 문서 하나의 세대와 결정 버전. 메모리 사본이 무엇을 다시 읽을지 고를 때 쓴다.
 *
 * @param archived 사람이 지워 보관한 정책인지
 */
public record PolicyVersion(String siteId, long generation, long version, boolean archived) {

    public static PolicyVersion of(String siteId, long generation, long version, boolean archived) {
        return new PolicyVersion(siteId, generation, version, archived);
    }

    public static PolicyVersion from(SitePolicy policy) {
        return new PolicyVersion(policy.siteId(), policy.generation(), policy.version(), policy.archived());
    }
}
