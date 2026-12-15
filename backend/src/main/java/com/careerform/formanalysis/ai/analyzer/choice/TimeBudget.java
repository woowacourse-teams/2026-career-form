package com.careerform.formanalysis.ai.analyzer.choice;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

import org.slf4j.MDC;

import com.careerform.ai.model.AnalysisFailedException;

/**
 * 분석 요청 하나가 모델 호출에 쓸 수 있는 시간. 시한을 넘기면 일이 끝나기를 기다리지 않고 분석 실패로 돌린다.
 * 늦게 끝난 일의 결과는 버린다. 모델 호출 하나의 응답 제한과 달리 재시도와 폴백까지 합친 시간에 건다.
 * 시한이 없는 예산은 평가와 테스트가 쓰며, 일을 부른 스레드에서 그대로 실행한다.
 */
public final class TimeBudget {

    private static final Duration FOREVER = Duration.ofDays(365);

    private final Duration limit;
    private final boolean limited;

    private TimeBudget(Duration limit, boolean limited) {
        this.limit = limit;
        this.limited = limited;
    }

    public static TimeBudget of(Duration limit) {
        if (limit.isZero() || limit.isNegative()) {
            throw new IllegalStateException("Invalid analysis deadline");
        }
        return new TimeBudget(limit, true);
    }

    /**
     * 모델 호출 하나가 가장 오래 걸릴 때({@code slowestCall})를 담을 수 있는 시한만 만든다.
     * 그보다 짧으면 폴백 모델이 답하기 전에 끊기므로 거부한다.
     */
    public static TimeBudget covering(Duration limit, Duration slowestCall) {
        if (limit.compareTo(slowestCall) < 0) {
            throw new IllegalStateException("Analysis deadline is shorter than the slowest model call: " + slowestCall);
        }
        return of(limit);
    }

    public static TimeBudget unlimited() {
        return new TimeBudget(FOREVER, false);
    }

    /** 지금부터 시한까지 남은 시간을 재는 기준 시각(나노초). {@link System#nanoTime()}과 비교한다. */
    long deadlineNanos() {
        return System.nanoTime() + limit.toNanos();
    }

    /** 일을 시한 안에서 실행한다. 일이 던진 예외는 그대로 올리고, 시한을 넘기면 {@link AnalysisFailedException}을 던진다. */
    public <T> T call(Supplier<T> work) {
        if (!limited) {
            return work.get();
        }
        Map<String, String> logging = Optional.ofNullable(MDC.getCopyOfContextMap()).orElseGet(Map::of);
        CompletableFuture<Supplier<T>> outcome = new CompletableFuture<>();
        ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
        try {
            executor.submit(() -> {
                MDC.setContextMap(logging);
                outcome.complete(attempt(work));
            });
            return outcome.get(limit.toNanos(), TimeUnit.NANOSECONDS).get();
        }
        catch (TimeoutException exception) {
            throw new AnalysisFailedException("분석 시한을 넘겼습니다", exception);
        }
        catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AnalysisFailedException("분석이 중단되었습니다", exception);
        }
        catch (ExecutionException exception) {
            throw new IllegalStateException(exception.getCause());
        }
        finally {
            executor.shutdownNow();
        }
    }

    /** 일의 결과나 예외를 다시 꺼낼 수 있게 담는다. 예외를 원래 타입 그대로 부른 스레드에서 다시 던지기 위해서다. */
    private static <T> Supplier<T> attempt(Supplier<T> work) {
        try {
            T value = work.get();
            return () -> value;
        }
        catch (RuntimeException failure) {
            return () -> {
                throw failure;
            };
        }
    }
}
