package com.careerform.ai.model;

import java.util.Map;

/**
 * 모델 요청에 들어가는 고정 문구(지시문, 선택지 설명, 혼동 기준)를 이름별로 내놓는다.
 * 요청마다 달라지는 질문 번호는 {@link #QUESTION_ID_PLACEHOLDER}로 둔다. 요청마다 달라지는 사용자 값은 넣지 않는다.
 * 호출한 쪽은 이 조각들로 프롬프트 버전을 식별할 수 있다.
 */
public interface PromptSource {

    String QUESTION_ID_PLACEHOLDER = "{questionId}";

    String promptSourceId();

    Map<String, String> promptParts();
}
