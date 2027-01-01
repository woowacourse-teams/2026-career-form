package com.careerform.quality.review;

import java.util.Arrays;
import java.util.Locale;

/**
 * 같은 일을 여러 번 돌려 잰 시간의 중앙값, p99, 최댓값. 단위는 밀리초다.
 * 측정 테스트가 PR에 적을 값을 한 줄로 찍는 데 쓴다.
 */
record Timings(String what, int runs, double p50, double p99, double max) {

    private static final double NANOS_PER_MILLI = 1_000_000.0;

    /** 먼저 warmUp번 돌려 데운 뒤 runs번 잰다. */
    static Timings measure(String what, int warmUp, int runs, Runnable action) {
        for (int run = 0; run < warmUp; run++) {
            action.run();
        }
        long[] nanos = new long[runs];
        for (int run = 0; run < runs; run++) {
            long startedAt = System.nanoTime();
            action.run();
            nanos[run] = System.nanoTime() - startedAt;
        }
        return of(what, nanos);
    }

    static Timings of(String what, long[] nanos) {
        long[] sorted = nanos.clone();
        Arrays.sort(sorted);
        int last = sorted.length - 1;
        int p99 = Math.max(0, (int) Math.ceil(sorted.length * 0.99) - 1);
        return new Timings(what, sorted.length, sorted[last / 2] / NANOS_PER_MILLI, sorted[p99] / NANOS_PER_MILLI,
            sorted[last] / NANOS_PER_MILLI);
    }

    /** 테스트 결과 파일의 표준 출력에 남긴다. */
    Timings printed() {
        System.out.println(String.format(Locale.ROOT, "REVIEW_MEASURE %s runs=%d p50=%.3fms p99=%.3fms max=%.3fms",
            what, runs, p50, p99, max));
        return this;
    }
}
