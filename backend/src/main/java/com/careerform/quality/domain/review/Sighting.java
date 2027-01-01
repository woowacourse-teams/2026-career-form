package com.careerform.quality.domain.review;

import java.util.Set;

/**
 * 요청 하나에서 칸 서명 하나가 보인 모습. 서명이 같은 칸이 여럿이면 하나로 합친다.
 *
 * @param aiAnswers 그 칸들의 AI 자리의 답. 서로 달랐으면 둘 이상이다
 * @param shownAnswers 그 칸들의 응답에 나간 답
 * @param minConfidence 그 칸들의 AI 확신도 가운데 가장 낮은 값
 */
public record Sighting(
    String signature,
    String name,
    String sectionName,
    String category,
    String control,
    Set<ReviewAnswer> aiAnswers,
    Set<ReviewAnswer> shownAnswers,
    double minConfidence
) {

    public Sighting {
        aiAnswers = Set.copyOf(aiAnswers);
        shownAnswers = Set.copyOf(shownAnswers);
    }
}
