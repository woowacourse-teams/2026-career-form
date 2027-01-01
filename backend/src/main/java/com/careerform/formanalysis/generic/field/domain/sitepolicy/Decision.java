package com.careerform.formanalysis.generic.field.domain.sitepolicy;

/**
 * 사람이 한 장을 확인해 칸 하나에 내린 결정. 이름이 그대로 저장되므로 바꾸지 않는다.
 */
public enum Decision {
    /** 한 장에 보였던 답을 그대로 낸다. */
    APPROVED,
    /** 사람이 체크를 풀어 뺀 칸. 답을 내지 않는다. */
    EXCLUDED,
    /** 응답에 답이 나가지 않던 칸을 그대로 둔 것. 답을 내지 않는다. */
    UNFILLED
}
