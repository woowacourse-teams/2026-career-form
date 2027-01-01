package com.careerform.formanalysis.generic.field.domain.sitepolicy;

import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * 사이트 정책이 칸 하나에 정해 둔 것.
 *
 * @param aiAnswer 관측된 AI 자리의 답. AI의 답이 들어가던 자리에 넣어 보정이 관측 때와 같게 돌게 한다
 * @param aiConfidence 그 답의 확신도 최솟값
 * @param shownAnswer 사람이 한 장에서 본 답. 통과시킨 칸은 보정 뒤 이 답으로 고정한다
 */
public record FieldDecision(Decision decision, FieldAnswer aiAnswer, double aiConfidence, FieldAnswer shownAnswer) {

    private static final double APPROVED_CONFIDENCE = 1.0;
    private static final double NO_ANSWER_CONFIDENCE = 0.0;

    public FieldDecision {
        Objects.requireNonNull(decision);
        Objects.requireNonNull(aiAnswer);
        Objects.requireNonNull(shownAnswer);
    }

    /** 응답에 나갈 답. 통과시킨 칸은 사람이 한 장에서 본 답이고, 뺀 칸과 채우지 않는 칸은 무응답이다. */
    public FieldAnswer fixedAnswer() {
        if (decision == Decision.APPROVED) {
            return shownAnswer;
        }
        return FieldAnswer.NONE;
    }

    /** 두 답에 든 프로필 항목 이름. 답이 없는 자리는 뺀다. */
    public List<String> profileFieldKeys() {
        return Stream.of(aiAnswer, shownAnswer)
            .map(FieldAnswer::profileFieldKey)
            .filter(Objects::nonNull)
            .toList();
    }

    /** 응답에 나갈 확신도. 사람이 통과시킨 답은 1.0이고 무응답은 AI의 답이 빠진 칸처럼 0.0이다. */
    public double fixedConfidence() {
        if (decision == Decision.APPROVED) {
            return APPROVED_CONFIDENCE;
        }
        return NO_ANSWER_CONFIDENCE;
    }
}
