package com.careerform.quality.service.review;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** 테스트에서 관측 기록 대기열이 비기를 기다린다. */
public final class RecorderQueues {

    private RecorderQueues() {
    }

    /** 지금까지 받은 기록이 모두 끝날 때까지 기다린다. 기록은 받은 차례대로 하나씩 처리된다. */
    public static void drain(RecorderQueue queue) throws InterruptedException {
        CountDownLatch done = new CountDownLatch(1);
        assertThat(queue.offer(done::countDown)).isTrue();
        assertThat(done.await(5, TimeUnit.SECONDS)).isTrue();
    }
}
