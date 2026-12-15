package com.careerform.ai.model;

/**
 * 공급자 호출이 실패한 이유의 공통 분류. 공급자마다 다른 상태 코드와 예외를 클라이언트가 이 값으로 바꿔 올린다.
 * 재시도, 폴백, 서킷은 상태 코드를 다시 해석하지 않고 아래 세 질문만 본다.
 * 입력 토큰 초과는 여기 없고 {@link TokenLimitExceededException}으로 알린다.
 */
public enum FailureKind {
    /** 공급자가 바로 거절했다. 과부하(529)와 서버 오류(5xx). */
    PROVIDER_REJECTED(true, true, true),
    /** 공급자가 답하지 않았다. 시간 초과와 연결 실패. */
    PROVIDER_UNREACHABLE(false, true, true),
    /** 우리 사용량이 공급자 한도를 넘었다(429). 공급자 장애가 아니므로 서킷에 세지 않는다. */
    RATE_LIMITED(true, true, false),
    /** 키나 결제 문제(401, 결제 한도 429). 다시 보내도 같다. */
    ACCOUNT(false, true, true),
    /** 요청이 잘못됐거나 응답을 쓸 수 없다. 다른 공급자로 넘겨 가리지 않는다. */
    BAD_REQUEST(false, false, false);

    private final boolean retryable;
    private final boolean fallbackTarget;
    private final boolean countsForCircuit;

    FailureKind(boolean retryable, boolean fallbackTarget, boolean countsForCircuit) {
        this.retryable = retryable;
        this.fallbackTarget = fallbackTarget;
        this.countsForCircuit = countsForCircuit;
    }

    /** 같은 공급자에 다시 보내 볼 만한가. */
    public boolean retryable() {
        return retryable;
    }

    /** 다른 공급자에 같은 질문을 넘겨도 되는가. */
    public boolean fallbackTarget() {
        return fallbackTarget;
    }

    /** 서킷이 공급자 실패로 세는가. */
    public boolean countsForCircuit() {
        return countsForCircuit;
    }
}
