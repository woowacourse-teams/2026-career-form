package com.careerform.quality.dto.response;

import java.util.Set;

import com.careerform.quality.domain.review.ReviewSheet;

/** 확인 한 번으로 정한 칸 수. */
public record ReviewDecisionResponse(long approved, long excluded, long unfilled) {

    /** 사람이 본 장과 그 장에서 뺀 칸의 서명으로 센다. 체크할 수 있는 칸 가운데 빼지 않은 칸이 통과시킨 칸이다. */
    public static ReviewDecisionResponse of(ReviewSheet sheet, Set<String> excluded) {
        return new ReviewDecisionResponse(sheet.checkable().size() - excluded.size(), excluded.size(),
            sheet.unfilled().size());
    }
}
