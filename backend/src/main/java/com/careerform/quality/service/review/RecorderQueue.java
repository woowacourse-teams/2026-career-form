package com.careerform.quality.service.review;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 관측 기록이 차례를 기다리는 곳. 스레드 하나가 하나씩 처리해 같은 사이트의 쓰기가 서로 어긋나지 않게 한다.
 * 칸 매칭 요청은 여기에 넣기만 하고 기다리지 않는다. 가득 차면 새 기록을 버려 요청 스레드를 막지 않는다.
 */
public final class RecorderQueue implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(RecorderQueue.class);

    private final ThreadPoolExecutor worker;
    private final AtomicLong dropped = new AtomicLong();

    public RecorderQueue(int capacity) {
        this.worker = new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(capacity),
            task -> {
                Thread thread = new Thread(task, "review-recorder");
                thread.setDaemon(true);
                return thread;
            });
    }

    /** 기록을 받아 둔다. 받았으면 true, 가득 차거나 멈춰서 버렸으면 false다. */
    public boolean offer(Runnable record) {
        try {
            worker.execute(() -> runSafely(record));
            return true;
        }
        catch (RejectedExecutionException full) {
            dropped.incrementAndGet();
            return false;
        }
    }

    public long dropped() {
        return dropped.get();
    }

    @Override
    public void close() {
        worker.shutdownNow();
    }

    private static void runSafely(Runnable record) {
        try {
            record.run();
        }
        catch (RuntimeException exception) {
            log.warn("REVIEW_RECORD_FAILED failure={}", exception.getClass().getSimpleName());
        }
    }
}
