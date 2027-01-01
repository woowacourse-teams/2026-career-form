package com.careerform.quality.service.review;

import java.time.Clock;

import com.careerform.quality.repository.review.InMemoryReviewStore;
import com.careerform.quality.service.QualityAsyncService;

/** 테스트에서 실행 대응표를 짧게 만든다. */
public final class ExecutionLedgers {

    private ExecutionLedgers() {
    }

    /** 아무 정책도 없는 대응표. 실행 대응표가 관심사가 아닌 테스트가 자리를 채울 때 쓴다. */
    public static ExecutionLedger idle() {
        // 기록 대기열은 기록을 처음 받을 때 스레드를 만든다. 쓰지 않으면 닫을 것이 없다.
        return new ExecutionLedger(new InMemoryReviewStore(), new RecorderQueue(1), Clock.systemUTC());
    }

    /** 보고를 quality에 넘기고 빈 대응표에 알리는 보고 받기. */
    public static ExecutionReports idleReports(QualityAsyncService qualityAsyncService) {
        return new ExecutionReports(qualityAsyncService, idle());
    }
}
