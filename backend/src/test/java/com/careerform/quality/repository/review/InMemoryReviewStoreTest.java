package com.careerform.quality.repository.review;

import org.junit.jupiter.api.DisplayName;

@DisplayName("메모리 검토 저장소(테스트 도우미)의 저장소 계약")
class InMemoryReviewStoreTest extends ReviewStoreContract {

    private final InMemoryReviewStore store = new InMemoryReviewStore();

    @Override
    protected ReviewStore store() {
        return store;
    }
}
