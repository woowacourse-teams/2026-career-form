package com.careerform.ai.observation;

/**
 * 모델 호출 한 번의 시작과 끝을 앱의 지표·로그로 넘기는 포트. 프롬프트, 응답 본문, 키는 넘기지 않는다.
 * 앱이 구현하지 않으면 {@link #NONE}을 쓴다.
 */
public interface ModelCallObserver {

    ModelCallObserver NONE = new ModelCallObserver() {
    };

    /** 공급자에 요청을 보내기 직전에 부른다. stage는 호출을 구분하는 짧은 이름이다. */
    default void started(String provider, String stage) {
    }

    /** 호출이 끝났을 때 성공·실패와 상관없이 한 번 부른다. */
    default void finished(Finished call) {
    }

    /**
     * 끝난 호출. {@code called}가 false면 공급자에 보내기 전에 실패했다.
     * {@code observedModel}은 공급자가 응답에 적은 모델 이름이고, 모르면 null이다.
     */
    record Finished(
        String provider,
        String operation,
        long durationNanos,
        boolean called,
        RuntimeException failure,
        String observedModel
    ) {
    }
}
