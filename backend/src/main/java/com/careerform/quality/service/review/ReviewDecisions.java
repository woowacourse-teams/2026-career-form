package com.careerform.quality.service.review;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import lombok.RequiredArgsConstructor;

import com.careerform.quality.domain.review.PolicyField;
import com.careerform.quality.domain.review.ReviewSheet;
import com.careerform.quality.domain.review.SitePolicy;
import com.careerform.quality.dto.request.ReviewDecisionRequest;
import com.careerform.quality.dto.response.ReviewDecisionResponse;
import com.careerform.quality.exception.ReviewException;
import com.careerform.quality.exception.ReviewException.Reason;
import com.careerform.quality.repository.review.ReviewStore;
import com.careerform.quality.repository.review.ReviewStore.Durability;

/**
 * 검토 장의 확인을 사이트 정책으로 만든다. 관측과 정책을 한 번 읽어 장을 만들고, 그 장이 사람이 본 장과 같을 때만
 * 그때 읽은 내용으로 정책을 쓴다. 쓰기는 읽은 문서가 그대로일 때만 되므로 같은 장에 확인이 겹쳐도 하나만 정책이 된다.
 */
@RequiredArgsConstructor
public final class ReviewDecisions {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    private final ReviewStore store;
    private final PolicyCopy copy;
    private final ReviewSheets sheets;
    private final Clock clock;

    public ReviewDecisionResponse decide(String siteId, ReviewDecisionRequest request) {
        require(copy.loaded(), Reason.NOT_LOADED);
        Optional<SitePolicy> policy = store.activePolicy(siteId);
        ReviewSheet sheet = sheets.open(store.activeObservation(siteId), policy);
        require(sheet.revision().equals(request.revision()), Reason.SHEET_CHANGED);
        Set<String> excluded = Set.copyOf(request.excluded());
        require(sheet.checkableSignatures().containsAll(excluded), Reason.UNKNOWN_FIELD);
        SitePolicy written = write(sheet, policy, excluded);
        // 저장에 성공한 뒤에만 사본을 고친다. 다음 칸 매칭 요청부터 이 결정으로 답한다.
        copy.apply(written);
        return ReviewDecisionResponse.of(sheet.checkable().size() - excluded.size(), excluded.size(),
            sheet.unfilled().size());
    }

    /** 정책 문서를 새로 만드는 곳은 여기뿐이다. 이미 있으면 읽은 버전이 그대로일 때만 바꿔 쓴다. */
    private SitePolicy write(ReviewSheet sheet, Optional<SitePolicy> policy, Set<String> excluded) {
        String today = LocalDate.now(clock.withZone(SEOUL)).toString();
        List<PolicyField> fields = sheet.decide(excluded);
        if (policy.isEmpty()) {
            SitePolicy created = SitePolicy.decide(sheet.site().siteId(), sheet.site().host(),
                sheet.site().generation(), today, fields);
            require(store.insert(created), Reason.SHEET_CHANGED);
            return created;
        }
        SitePolicy next = policy.get().redecided(today, fields);
        require(store.replace(policy.get(), next, Durability.JOURNALED), Reason.SHEET_CHANGED);
        return next;
    }

    private static void require(boolean condition, Reason reason) {
        if (!condition) {
            throw new ReviewException(reason);
        }
    }
}
