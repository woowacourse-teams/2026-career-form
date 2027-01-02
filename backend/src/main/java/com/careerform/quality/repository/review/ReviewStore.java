package com.careerform.quality.repository.review;

import java.util.List;
import java.util.Optional;

import com.careerform.quality.domain.review.ObservationSummary;
import com.careerform.quality.domain.review.PolicyVersion;
import com.careerform.quality.domain.review.ReviewDaily;
import com.careerform.quality.domain.review.SiteObservation;
import com.careerform.quality.domain.review.SitePolicy;

/**
 * 사이트 관측, 사이트 정책, 일별 집계를 읽고 쓴다. 트랜잭션 없이 문서 하나의 조건부 쓰기로 지킨다.
 * 바꿔 쓰기는 읽은 문서 버전이 그대로일 때만 성공하고, 어긋나면 false를 돌려 부른 쪽이 다시 읽게 한다.
 */
public interface ReviewStore {

    Optional<SiteObservation> activeObservation(String siteId);

    List<ObservationSummary> activeObservations();

    boolean insert(SiteObservation observation);

    boolean replace(SiteObservation previous, SiteObservation next, Durability durability);

    Optional<SitePolicy> activePolicy(String siteId);

    /** 적용 중인 정책 전부. 칸까지 통째로 읽는다. 검토 화면의 목록과 요약이 쓴다. */
    List<SitePolicy> activePolicies();

    /** 보관한 정책까지 모든 정책 문서의 세대와 결정 버전. 칸별 결정은 읽지 않는다. */
    List<PolicyVersion> policyVersions();

    /** 정책은 사람의 확인으로만 생기므로 저널 기록을 기다린다. */
    boolean insert(SitePolicy policy);

    boolean replace(SitePolicy previous, SitePolicy next, Durability durability);

    /** 보관한 문서까지 통틀어 그 사이트의 가장 큰 세대. 없으면 0이다. */
    long latestGeneration(String siteId);

    void addDaily(String day, long fields, long decided);

    List<ReviewDaily> dailySince(String day);

    static void requireNextVersion(String previousId, long previousVersion, String nextId, long nextVersion) {
        if (!previousId.equals(nextId)) {
            throw new IllegalArgumentException("다른 문서로 바꿔 쓸 수 없습니다");
        }
        if (nextVersion != previousVersion + 1) {
            throw new IllegalArgumentException("문서 버전은 하나씩 올려야 합니다");
        }
    }

    /** 쓰기가 끝났다고 보는 기준. */
    enum Durability {
        /** 요청마다 쌓는 기록. 잃어도 다시 쌓인다. */
        ACKNOWLEDGED,
        /** 사람의 결정을 담는 쓰기. 디스크의 저널에 적힐 때까지 기다린다. */
        JOURNALED
    }
}
