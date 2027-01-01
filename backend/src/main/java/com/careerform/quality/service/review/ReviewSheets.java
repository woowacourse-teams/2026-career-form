package com.careerform.quality.service.review;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import lombok.RequiredArgsConstructor;

import com.careerform.quality.domain.review.ExampleValues;
import com.careerform.quality.domain.review.ObservationSummary;
import com.careerform.quality.domain.review.ReviewSheet;
import com.careerform.quality.domain.review.SiteObservation;
import com.careerform.quality.domain.review.SitePolicy;
import com.careerform.quality.domain.review.SiteWaiting;
import com.careerform.quality.dto.response.ReviewPoliciesResponse;
import com.careerform.quality.dto.response.ReviewSheetResponse;
import com.careerform.quality.dto.response.ReviewSheetsResponse;
import com.careerform.quality.dto.response.ReviewSummaryResponse;
import com.careerform.quality.dto.response.ReviewSummaryResponse.PolicyShare;
import com.careerform.quality.exception.ReviewException;
import com.careerform.quality.exception.ReviewException.Reason;
import com.careerform.quality.repository.review.ReviewStore;

/**
 * 검토 페이지가 읽는 것. 검토 대기 여부는 저장해 두지 않고, 읽을 때 관측과 정책을 견주어 계산한다.
 * 그래서 관측 문서와 정책 문서가 따로 쓰여도 빈 장이 목록에 남지 않는다. 조회는 아무것도 바꾸지 않는다.
 */
@RequiredArgsConstructor
public final class ReviewSheets {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    /** 정책이 정한 칸의 비율을 보는 날짜 수. 오늘을 포함한다. */
    private static final int SHARE_DAYS = 7;

    private final ReviewStore store;
    private final PolicyCopy copy;
    private final ExampleValues examples;
    private final Clock clock;

    public ReviewSummaryResponse summary() {
        requireLoaded();
        List<SitePolicy> policies = store.activePolicies();
        long waitingSites = sites(policies, store.activeObservations()).stream().filter(SiteWaiting::waiting).count();
        String since = LocalDate.now(clock.withZone(SEOUL)).minusDays(SHARE_DAYS - 1L).toString();
        PolicyShare share = PolicyShare.from(SHARE_DAYS, store.dailySince(since));
        return ReviewSummaryResponse.of(waitingSites, policies.size(), share);
    }

    public ReviewSheetsResponse sheets() {
        return ReviewSheetsResponse.from(waiting());
    }

    /** 검토를 기다리는 사이트. 요청이 최근에 온 사이트가 앞선다. 알림 작업도 이 계산을 쓴다. */
    public List<SiteWaiting> waiting() {
        requireLoaded();
        return sites(store.activePolicies(), store.activeObservations()).stream()
            .filter(SiteWaiting::waiting)
            .sorted(Comparator.comparing((SiteWaiting site) -> site.site().lastRequestedOn()).reversed()
                .thenComparing(site -> site.site().host()))
            .toList();
    }

    public ReviewSheetResponse sheet(String siteId) {
        requireLoaded();
        Optional<SitePolicy> policy = store.activePolicy(siteId);
        return ReviewSheetResponse.of(open(store.activeObservation(siteId), policy), examples);
    }

    /** 적용 중인 정책. 정책을 쓰지 않는 host의 정책도 지울 수 있게 함께 보인다. */
    public ReviewPoliciesResponse policies() {
        requireLoaded();
        List<SitePolicy> policies = store.activePolicies();
        List<ObservationSummary> observed = store.activeObservations();
        return ReviewPoliciesResponse.of(policies, observed, sites(policies, observed));
    }

    /**
     * 읽어 둔 관측과 정책으로 장을 만든다. 확인도 같은 규칙으로 장을 만들어, 사람이 본 장과 같은지 견준다.
     * 정책을 쓰지 않는 host이거나 검토를 기다리는 장이 아니면 없다고 알린다.
     */
    public ReviewSheet open(Optional<SiteObservation> observation, Optional<SitePolicy> policy) {
        return observation
            .filter(found -> copy.usesPolicy(found.host()))
            .map(found -> ReviewSheet.of(found, policy))
            .filter(ReviewSheet::waiting)
            .orElseThrow(() -> new ReviewException(Reason.NO_SHEET));
    }

    /** 정책을 쓰는 host의 사이트마다 기다리는 칸을 센다. */
    private List<SiteWaiting> sites(List<SitePolicy> policies, List<ObservationSummary> observed) {
        Map<String, SitePolicy> bySite = new HashMap<>();
        policies.forEach(policy -> bySite.put(policy.siteId(), policy));
        return observed.stream()
            .filter(site -> copy.usesPolicy(site.host()))
            .map(site -> SiteWaiting.of(site, Optional.ofNullable(bySite.get(site.siteId()))))
            .toList();
    }

    private void requireLoaded() {
        if (!copy.loaded()) {
            throw new ReviewException(Reason.NOT_LOADED);
        }
    }
}
