package com.careerform.quality.service.review;

import java.util.List;

import com.careerform.quality.repository.review.ReviewStore;

/** 테스트에서 감시를 짧게 만든다. 감시 차례는 처음부터 센다. */
public final class PolicyWatches {

    private PolicyWatches() {
    }

    public static PolicyWatch of(ReviewStore store) {
        return new PolicyWatch(store, new PolicyCopy(store, Exchanges.SIGNATURES, List.of()), new WatchTurns());
    }
}
