package com.careerform.ai.model;

public final class TokenLimitExceededException extends RuntimeException {

    public TokenLimitExceededException() {
        super("모델 요청이 공급자 입력 토큰 한도를 넘었습니다");
    }
}
