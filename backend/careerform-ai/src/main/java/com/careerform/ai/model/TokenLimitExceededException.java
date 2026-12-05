package com.careerform.ai.model;

public final class TokenLimitExceededException extends RuntimeException {

    public TokenLimitExceededException() {
        super("Jev 분석 요청이 공급자 토큰 한도를 넘었습니다");
    }
}
