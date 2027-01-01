package com.careerform.quality.dto.response;

/** 확인 한 번으로 정한 칸 수. */
public record ReviewDecisionResponse(long approved, long excluded, long unfilled) {

    public static ReviewDecisionResponse of(long approved, long excluded, long unfilled) {
        return new ReviewDecisionResponse(approved, excluded, unfilled);
    }
}
