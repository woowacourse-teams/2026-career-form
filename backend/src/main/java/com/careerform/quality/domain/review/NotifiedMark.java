package com.careerform.quality.domain.review;

/** 검토 대기를 알렸을 때의 사이트 세대와 결정 버전. 지금 값과 같으면 다시 알리지 않는다. */
public record NotifiedMark(long generation, long version) {

    public static NotifiedMark of(long generation, long version) {
        return new NotifiedMark(generation, version);
    }
}
