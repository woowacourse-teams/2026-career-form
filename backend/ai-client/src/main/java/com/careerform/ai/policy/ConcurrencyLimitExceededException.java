package com.careerform.ai.policy;

/** 서버 전체 동시 호출 상한 대기가 시간을 넘었다. 공급자를 부르지 않았다. 값이나 응답 본문을 담지 않는다. */
public final class ConcurrencyLimitExceededException extends RuntimeException {

    public ConcurrencyLimitExceededException() {
        super("모델 동시 호출 상한 대기 시간을 넘었습니다", null, false, false);
    }
}
