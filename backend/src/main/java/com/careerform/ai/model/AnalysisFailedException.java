package com.careerform.ai.model;

/** 분석 실패. 모델 호출에서 난 실패는 종류를 담은 {@link ModelCallFailedException}으로 알린다. */
public class AnalysisFailedException extends RuntimeException {

    public AnalysisFailedException(String message) {
        super(message);
    }

    public AnalysisFailedException(String message, Throwable cause) {
        super(message, cause);
    }
}
