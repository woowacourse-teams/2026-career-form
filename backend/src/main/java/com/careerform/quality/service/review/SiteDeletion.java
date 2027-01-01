package com.careerform.quality.service.review;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

import lombok.RequiredArgsConstructor;

import com.careerform.quality.domain.review.SiteObservation;
import com.careerform.quality.domain.review.SitePolicy;
import com.careerform.quality.exception.ReviewException;
import com.careerform.quality.exception.ReviewException.Reason;
import com.careerform.quality.repository.review.ReviewStore;
import com.careerform.quality.repository.review.ReviewStore.Durability;

/**
 * 사이트를 지운다. DB에서 지우지 않고 정책과 관측을 보관해 적용과 목록에서 뺀다.
 * 두 문서를 묶는 트랜잭션이 없어 순서로 지킨다. 정책을 먼저 보관하고 사본에서 빼면 틀린 정책은 그때 멈춘다.
 * 그 뒤 관측을 보관하다 멈춰도, 다시 지우면 남은 쪽만 보관하고 끝난다.
 */
@RequiredArgsConstructor
public final class SiteDeletion {

    /** 기록 스레드의 쓰기와 겹쳐 어긋났을 때 다시 읽어 쓰는 횟수. */
    private static final int WRITE_ATTEMPTS = 5;

    private final ReviewStore store;
    private final PolicyCopy copy;
    private final Clock clock;

    public void delete(String siteId) {
        require(copy.loaded(), Reason.NOT_LOADED);
        Instant now = clock.instant();
        archivePolicy(siteId, now);
        archiveObservation(siteId, now);
        // 둘 다 보관된 것을 확인한 뒤에만 성공으로 답한다.
        require(store.activePolicy(siteId).isEmpty(), Reason.NOT_ARCHIVED);
        require(store.activeObservation(siteId).isEmpty(), Reason.NOT_ARCHIVED);
    }

    private void archivePolicy(String siteId, Instant now) {
        for (int attempt = 0; attempt < WRITE_ATTEMPTS; attempt++) {
            Optional<SitePolicy> policy = store.activePolicy(siteId);
            if (policy.isEmpty()) {
                return;
            }
            SitePolicy archived = policy.get().archived(now);
            if (store.replace(policy.get(), archived, Durability.JOURNALED)) {
                copy.apply(archived);
                return;
            }
        }
    }

    private void archiveObservation(String siteId, Instant now) {
        for (int attempt = 0; attempt < WRITE_ATTEMPTS; attempt++) {
            Optional<SiteObservation> observation = store.activeObservation(siteId);
            if (observation.isEmpty()) {
                return;
            }
            if (store.replace(observation.get(), observation.get().archived(now), Durability.JOURNALED)) {
                return;
            }
        }
    }

    private static void require(boolean condition, Reason reason) {
        if (!condition) {
            throw new ReviewException(reason);
        }
    }
}
