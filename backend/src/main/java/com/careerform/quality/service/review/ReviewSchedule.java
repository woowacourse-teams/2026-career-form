package com.careerform.quality.service.review;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

import lombok.RequiredArgsConstructor;

/** 검토 흐름의 주기 작업. */
@RequiredArgsConstructor
public final class ReviewSchedule {

    private static final Logger log = LoggerFactory.getLogger(ReviewSchedule.class);

    private final PolicyCopy copy;
    private final ReviewNotifier notifier;

    /**
     * 저장소의 정책을 사본에 합친다. 시작할 때 읽지 못한 서버는 여기서 정책을 되찾는다.
     * 읽지 못하면 마지막 사본을 그대로 쓰고 다음 차례에 다시 읽는다.
     */
    @Scheduled(
        fixedDelayString = "${career-form.quality.review.refresh-ms:60000}",
        initialDelayString = "${career-form.quality.review.refresh-ms:60000}"
    )
    public void refreshPolicies() {
        try {
            copy.refresh();
        }
        catch (RuntimeException exception) {
            log.warn("REVIEW_POLICY_COPY_UNAVAILABLE failure={}", exception.getClass().getSimpleName());
        }
    }

    /** 검토 대기를 알린다. 저장소나 전송에서 실패하면 알린 표시가 없어 다음 차례에 다시 본다. */
    @Scheduled(
        fixedDelayString = "${career-form.quality.review.notify-ms:300000}",
        initialDelayString = "${career-form.quality.review.notify-ms:300000}"
    )
    public void notifyWaiting() {
        try {
            notifier.notifyWaiting();
        }
        catch (RuntimeException exception) {
            log.warn("REVIEW_NOTIFY_FAILED failure={}", exception.getClass().getSimpleName());
        }
    }
}
