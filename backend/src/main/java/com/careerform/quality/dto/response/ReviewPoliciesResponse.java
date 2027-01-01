package com.careerform.quality.dto.response;

import java.util.List;

import com.careerform.formanalysis.generic.field.domain.signature.SiteKey;
import com.careerform.formanalysis.generic.field.domain.sitepolicy.Decision;
import com.careerform.quality.domain.review.SitePolicy;

/** 적용 중인 사이트 정책 목록. */
public record ReviewPoliciesResponse(List<Policy> policies) {

    public ReviewPoliciesResponse {
        policies = List.copyOf(policies);
    }

    /**
     * @param decidedOn 마지막으로 확인한 날짜(한국 시간)
     * @param lastRequestedOn 마지막 요청 날짜. 관측이 없으면 없다
     * @param skippedAlone 통과시킨 칸이 사용자의 검토에서 혼자 빠진 횟수의 합
     * @param waitingFields 결정을 기다리는 칸 수
     */
    public record Policy(
        String siteId,
        String host,
        String link,
        long approved,
        long excluded,
        long unfilled,
        String decidedOn,
        String lastRequestedOn,
        long skippedAlone,
        long waitingFields
    ) {

        public static Policy of(SitePolicy policy, String lastRequestedOn, long waitingFields) {
            SiteKey site = SiteKey.of(policy.host());
            return new Policy(policy.siteId(), site.host(), site.link(), policy.count(Decision.APPROVED),
                policy.count(Decision.EXCLUDED), policy.count(Decision.UNFILLED), policy.decidedOn(),
                lastRequestedOn, policy.skippedAlone(), waitingFields);
        }
    }
}
