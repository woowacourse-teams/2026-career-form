package com.careerform.ai.policy;

import java.util.Map;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

import lombok.RequiredArgsConstructor;

import com.careerform.ai.model.ChoiceModel;

/**
 * 공급자 호출마다 서버 전체 동시 호출 허가를 받는 선택 모델 데코레이터.
 * 같은 {@link Semaphore}를 넘긴 데코레이터끼리 상한을 나눠 쓴다. 허가를 {@code permitTimeoutMs} 안에 받지 못하면
 * 공급자를 부르지 않고 {@link ConcurrencyLimitExceededException}으로 실패한다.
 */
@RequiredArgsConstructor
public final class ConcurrencyLimitedChoiceModel implements ChoiceModel {

    private final ChoiceModel delegate;
    private final Semaphore permits;
    private final long permitTimeoutMs;

    /** 먼저 기다린 호출이 먼저 허가를 받는 상한을 만든다. */
    public static Semaphore permits(int maxConcurrent) {
        if (maxConcurrent < 1) {
            throw new IllegalStateException("Invalid generic field analysis configuration");
        }
        return new Semaphore(maxConcurrent, true);
    }

    /** 같은 상한과 대기 시간으로 다른 모델을 감싼다. */
    public ConcurrencyLimitedChoiceModel limit(ChoiceModel other) {
        return new ConcurrencyLimitedChoiceModel(other, permits, permitTimeoutMs);
    }

    @Override
    public String provider() {
        return delegate.provider();
    }

    @Override
    public String model() {
        return delegate.model();
    }

    @Override
    public Map<String, Judgement> answer(Object state, Map<String, Question> questions) {
        acquire();
        try {
            return delegate.answer(state, questions);
        }
        finally {
            permits.release();
        }
    }

    @Override
    public Map<String, String> choose(Object state, Map<String, Question> questions) {
        acquire();
        try {
            return delegate.choose(state, questions);
        }
        finally {
            permits.release();
        }
    }

    private void acquire() {
        try {
            if (!permits.tryAcquire(permitTimeoutMs, TimeUnit.MILLISECONDS)) {
                throw new ConcurrencyLimitExceededException();
            }
        }
        catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ConcurrencyLimitExceededException();
        }
    }
}
