package com.careerform.formanalysis.generic.field.domain.decision;

/** 이름이 사이트 관측과 사이트 정책에 그대로 저장된다. 이름을 바꾸면 저장된 정책을 읽지 못해 그 사이트는 정책이 답하지 않는다. */
public enum Inference {
    PAIRED_DATE,
    LANGUAGE_SCORE,
    LANGUAGE_GRADE
}
