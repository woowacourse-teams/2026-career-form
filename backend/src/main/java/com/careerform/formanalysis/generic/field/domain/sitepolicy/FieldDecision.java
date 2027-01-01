package com.careerform.formanalysis.generic.field.domain.sitepolicy;

import java.util.Objects;

/**
 * 사이트 정책이 칸 하나에 정해 둔 것.
 *
 * @param aiAnswer 관측된 AI 자리의 답. AI의 답이 들어가던 자리에 넣어 보정이 관측 때와 같게 돌게 한다
 * @param aiConfidence 그 답의 확신도 최솟값
 * @param shownAnswer 사람이 한 장에서 본 답. 통과시킨 칸은 보정 뒤 이 답으로 고정한다
 */
public record FieldDecision(Decision decision, FieldAnswer aiAnswer, double aiConfidence, FieldAnswer shownAnswer) {

    public FieldDecision {
        Objects.requireNonNull(decision);
        Objects.requireNonNull(aiAnswer);
        Objects.requireNonNull(shownAnswer);
    }
}
