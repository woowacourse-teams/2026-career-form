package com.careerform.quality.service.review;

import static com.careerform.quality.service.review.ReviewScenario.SITE;
import static com.careerform.quality.service.review.ReviewScenario.WATCH_CALLS;
import static com.careerform.quality.service.review.ReviewScenario.reasked;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.careerform.quality.dto.request.ReviewDecisionRequest;
import com.careerform.quality.service.QualityAiObserver;
import com.careerform.quality.service.QualityScope;

@DisplayName("감시 호출과 요청별 AI 호출 수")
class WatchCallCountTest {

    private static final String PROVIDER = "openai";
    private static final String OPERATION = "analysis";

    private final ReviewScenario scenario = ReviewScenario.loaded().ripen();
    private final QualityAiObserver observer = new QualityAiObserver();

    @AfterEach
    void stop() {
        scenario.close();
    }

    @Test
    @DisplayName("감시가 부른 AI 호출은 응답 뒤 기록 스레드에서 나가 quality가 요청마다 세는 호출 수에 섞이지 않는다")
    void watchCallsAreNotCountedForTheRequest() throws InterruptedException {
        scenario.decisions().decide(SITE,
            new ReviewDecisionRequest(scenario.sheets().sheet(SITE).revision(), List.of()));
        AtomicReference<String> watchThread = new AtomicReference<>();

        try (QualityScope request = QualityScope.open()) {
            // 응답을 만들면서 요청 스레드에서 나간 호출은 그 요청의 호출로 센다.
            observer.recorded(PROVIDER, OPERATION, "SUCCESS", 10);
            scenario.handOff(scenario.decided().reask(() -> {
                observer.recorded(PROVIDER, OPERATION, "SUCCESS", 10);
                watchThread.set(Thread.currentThread().getName());
                return reasked(Map.of());
            }).build());
            scenario.drain();

            assertThat(watchThread.get()).isNotNull().isNotEqualTo(Thread.currentThread().getName());
            assertThat(request.calls()).hasSize(1);
        }
        assertThat(scenario.watch().calls()).isEqualTo(WATCH_CALLS);
    }
}
