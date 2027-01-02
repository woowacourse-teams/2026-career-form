package com.careerform.quality.domain.review;

/** 사이트가 검토 대기가 된 까닭. */
public enum ReviewCause {
    /** 정책이 없는 사이트에 후보 칸이 생겼다. */
    NEW_SITE,
    /** 정책이 있는 사이트에 새 후보 칸이 생겼다. */
    NEW_FIELD,
    /** 통과시킨 칸에서 AI가 다른 답을 이어서 냈다. */
    MISMATCH
}
