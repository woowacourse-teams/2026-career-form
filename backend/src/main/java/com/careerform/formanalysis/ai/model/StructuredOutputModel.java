package com.careerform.formanalysis.ai.model;

/**
 * 구조화 출력 형식의 모델 포트. 시스템 프롬프트와 입력을 보내고, 출력 타입의 JSON 스키마에 맞춘 답을 그 타입으로 받는다.
 * 같은 형식을 쓰는 공급자는 이 인터페이스 구현 하나로 바꿔 끼운다.
 * 실패는 {@link com.careerform.formanalysis.common.exception.AnalysisFailedException}으로 알린다.
 */
public interface StructuredOutputModel {

    <O> O generate(String systemPrompt, Object input, Class<O> outputType);
}
