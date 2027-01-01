package com.careerform.quality.dto.response;

import java.util.List;

import com.careerform.quality.domain.review.ReviewDaily;

/**
 * 검토 페이지 맨 위의 수치.
 *
 * @param waitingSites 검토를 기다리는 사이트 수
 * @param policies 적용 중인 정책 수
 * @param policyShare 최근 칸 매칭 요청에 들어온 칸 가운데 정책이 정한 칸
 */
public record ReviewSummaryResponse(long waitingSites, long policies, PolicyShare policyShare) {

    public static ReviewSummaryResponse of(long waitingSites, long policies, PolicyShare policyShare) {
        return new ReviewSummaryResponse(waitingSites, policies, policyShare);
    }

    /**
     * @param days 집계한 날짜 수. 오늘을 포함한다
     * @param decidedByPolicy 정책이 정한 칸 수(통과, 뺌, 채우지 않음)
     * @param total 요청에 들어온 칸 수
     */
    public record PolicyShare(int days, long decidedByPolicy, long total) {

        public static PolicyShare of(int days, long decidedByPolicy, long total) {
            return new PolicyShare(days, decidedByPolicy, total);
        }

        /** 일별 집계를 더한 값. */
        public static PolicyShare from(int days, List<ReviewDaily> daily) {
            long total = daily.stream().mapToLong(ReviewDaily::fields).sum();
            long decided = daily.stream().mapToLong(ReviewDaily::decided).sum();
            return of(days, decided, total);
        }
    }
}
