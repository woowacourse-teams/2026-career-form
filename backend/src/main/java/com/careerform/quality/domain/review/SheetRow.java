package com.careerform.quality.domain.review;

import java.util.Arrays;
import java.util.List;

import com.careerform.formanalysis.generic.field.domain.sitepolicy.Decision;

/**
 * 검토 장의 줄 하나. 결정이 없는 후보 칸이거나, 통과시킨 뒤 다시 보게 된 칸이다.
 *
 * @param aiAnswer 관측된 AI 자리의 답(보정 전)
 * @param minConfidence 그 답의 확신도 최솟값
 * @param shownAnswer 응답에 나간 답. 검토자가 보고 통과시키는 답이다
 * @param seen 이 칸이 관측된 요청 수
 * @param reviewAnswer 다시 볼 칸일 때 감시가 본 AI의 새 답. 없으면 새 후보 칸이다
 */
public record SheetRow(
    String signature,
    String name,
    String sectionName,
    String category,
    String control,
    ReviewAnswer aiAnswer,
    double minConfidence,
    ReviewAnswer shownAnswer,
    long seen,
    ReviewAnswer reviewAnswer
) {

    /** 관측된 AI 확신도가 이보다 낮았던 줄은 검토자가 더 살펴보게 표시한다. */
    private static final double LOW_CONFIDENCE = 0.8;
    private static final String NO_VALUE = "\u0000";

    /** 결정이 없는 후보 칸. 후보 칸은 두 답이 각각 한 가지뿐이다. */
    public static SheetRow candidate(ObservedField field) {
        return new SheetRow(field.signature(), field.name(), field.sectionName(), field.category(), field.control(),
            field.aiAnswers().getFirst().answer(), field.minConfidence(), field.shownAnswers().getFirst().answer(),
            field.seen(), null);
    }

    /** 통과시킨 뒤 감시가 다시 보기를 붙인 칸. */
    public static SheetRow review(PolicyField field, long seen) {
        return new SheetRow(field.signature(), field.name(), field.sectionName(), field.category(), field.control(),
            field.aiAnswer(), field.aiConfidence(), field.shownAnswer(), seen, field.reviewAnswer());
    }

    public boolean review() {
        return reviewAnswer != null;
    }

    /** 응답에 나간 답이 없던 후보 칸. 체크 없이 따로 보이고 확인하면 채우지 않음으로 정해진다. */
    public boolean unfilled() {
        return !review() && !shownAnswer.answered();
    }

    public boolean lowConfidence() {
        return minConfidence < LOW_CONFIDENCE;
    }

    /** 새 후보 칸을 사람이 정한 결과. */
    public PolicyField decided(boolean excluded) {
        return PolicyField.decided(signature, decisionOf(excluded), name, sectionName, category, control, aiAnswer,
            minConfidence, shownAnswer);
    }

    /** 장의 내용이 달라졌는지 가리는 데 들어가는 값. 관측 횟수와 확신도는 넣지 않는다. */
    List<String> revisionParts() {
        return Arrays.asList(signature, name, text(aiAnswer), text(shownAnswer), text(reviewAnswer));
    }

    private Decision decisionOf(boolean excluded) {
        if (unfilled()) {
            return Decision.UNFILLED;
        }
        if (excluded) {
            return Decision.EXCLUDED;
        }
        return Decision.APPROVED;
    }

    private static String text(ReviewAnswer answer) {
        if (answer == null) {
            return NO_VALUE;
        }
        return String.join("\u0001", value(answer.key()), value(answer.binding()), value(answer.inference()));
    }

    private static String value(String text) {
        if (text == null) {
            return NO_VALUE;
        }
        return text;
    }
}
