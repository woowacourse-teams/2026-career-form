package com.careerform.quality.dto.response;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.careerform.formanalysis.generic.field.domain.signature.SiteKey;
import com.careerform.formanalysis.generic.field.domain.sitepolicy.Decision;
import com.careerform.quality.domain.review.ObservationSummary;
import com.careerform.quality.domain.review.SitePolicy;
import com.careerform.quality.domain.review.SiteWaiting;

/** 적용 중인 사이트 정책 목록. */
public record ReviewPoliciesResponse(List<Policy> policies) {

    public ReviewPoliciesResponse {
        policies = List.copyOf(policies);
    }

    /**
     * 최근에 확인한 사이트가 앞선다.
     *
     * @param observed 적용 중인 관측. 관측이 없는 사이트는 마지막 요청 날짜가 없다
     * @param waiting 정책을 쓰는 host의 사이트마다 센 기다리는 칸. 여기에 없는 사이트는 0이다
     */
    public static ReviewPoliciesResponse of(
        List<SitePolicy> policies,
        List<ObservationSummary> observed,
        List<SiteWaiting> waiting
    ) {
        Map<String, ObservationSummary> observedBySite = new HashMap<>();
        observed.forEach(site -> observedBySite.put(site.siteId(), site));
        Map<String, SiteWaiting> waitingBySite = new HashMap<>();
        waiting.forEach(site -> waitingBySite.put(site.site().siteId(), site));
        return new ReviewPoliciesResponse(policies.stream()
            .sorted(Comparator.comparing(SitePolicy::decidedOn).reversed().thenComparing(SitePolicy::host))
            .map(policy -> Policy.of(policy, Optional.ofNullable(observedBySite.get(policy.siteId())),
                Optional.ofNullable(waitingBySite.get(policy.siteId()))))
            .toList());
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

        private static Policy of(
            SitePolicy policy,
            Optional<ObservationSummary> observed,
            Optional<SiteWaiting> waiting
        ) {
            SiteKey site = SiteKey.of(policy.host());
            return new Policy(policy.siteId(), site.host(), site.link(), policy.count(Decision.APPROVED),
                policy.count(Decision.EXCLUDED), policy.count(Decision.UNFILLED), policy.decidedOn(),
                observed.map(ObservationSummary::lastRequestedOn).orElse(null), policy.skippedAlone(),
                waiting.map(SiteWaiting::fields).orElse(0L));
        }
    }
}
