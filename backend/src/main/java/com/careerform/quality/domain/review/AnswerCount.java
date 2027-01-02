package com.careerform.quality.domain.review;

import java.util.Objects;

/** 칸 하나에서 같은 답이 관측된 횟수. */
public record AnswerCount(ReviewAnswer answer, long count) {

    public AnswerCount {
        Objects.requireNonNull(answer);
    }

    public static AnswerCount of(ReviewAnswer answer, long count) {
        return new AnswerCount(answer, count);
    }
}
