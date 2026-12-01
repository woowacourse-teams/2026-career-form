package com.careerform.notification.service;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import com.careerform.notification.service.PushDispatcher.Cycle;

/** 발송 한 주기의 건수. 발송 스레드가 함께 올린다. */
final class PushCycleCounters {

    final AtomicInteger due = new AtomicInteger();
    final AtomicInteger claimed = new AtomicInteger();
    final AtomicInteger accepted = new AtomicInteger();
    final AtomicInteger retried = new AtomicInteger();
    final AtomicInteger abandoned = new AtomicInteger();
    final AtomicInteger skipped = new AtomicInteger();
    final AtomicInteger stale = new AtomicInteger();

    Cycle cycle(Duration duration) {
        return new Cycle(due.get(), claimed.get(), accepted.get(), retried.get(), abandoned.get(), skipped.get(),
            stale.get(), duration);
    }
}
