package com.careerform.quality.domain.review;

import java.util.Collection;
import java.util.Objects;
import java.util.Optional;

import com.careerform.formanalysis.generic.field.domain.sitepolicy.Decision;
import com.careerform.formanalysis.generic.field.domain.sitepolicy.FieldDecision;

/**
 * 사이트 정책이 정한 칸 하나.
 *
 * @param aiAnswer 관측된 AI 자리의 답(보정 전). 정책이 답할 때 AI의 답이 들어가던 자리에 넣는다
 * @param aiConfidence 그 답의 확신도 최솟값. 보정이 관측 때와 같게 돌도록 함께 넣는다
 * @param shownAnswer 한 장에 보였던 답. 통과시킨 칸은 보정 뒤 이 답으로 고정한다
 * @param watchAnswer 감시가 AI의 새 답과 견주는 기준
 * @param reviewAnswer 다시 보기가 붙었을 때 감시가 본 AI의 새 답. 없으면 다시 볼 칸이 아니다
 * @param mismatches 감시에서 AI가 기준과 다른 답을 연속으로 낸 횟수
 * @param skippedAlone 통과시킨 칸 가운데 이 칸만 사용자의 검토에서 빠진 횟수
 */
public record PolicyField(
    String signature,
    Decision decision,
    String name,
    String sectionName,
    String category,
    String control,
    ReviewAnswer aiAnswer,
    double aiConfidence,
    ReviewAnswer shownAnswer,
    ReviewAnswer watchAnswer,
    ReviewAnswer reviewAnswer,
    int mismatches,
    long skippedAlone
) {

    /** 감시에서 AI가 이만큼 연속으로 다른 답을 내면 사람에게 다시 묻는다. */
    private static final int MISMATCH_LIMIT = 2;

    public PolicyField {
        Objects.requireNonNull(signature);
        Objects.requireNonNull(decision);
        aiAnswer = aiAnswer == null ? ReviewAnswer.NONE : aiAnswer;
        shownAnswer = shownAnswer == null ? ReviewAnswer.NONE : shownAnswer;
        watchAnswer = watchAnswer == null ? aiAnswer : watchAnswer;
    }

    /** 사람이 방금 정한 칸. 감시는 관측된 AI 자리의 답을 기준으로 삼는다. */
    public static PolicyField decided(
        String signature,
        Decision decision,
        String name,
        String sectionName,
        String category,
        String control,
        ReviewAnswer aiAnswer,
        double aiConfidence,
        ReviewAnswer shownAnswer
    ) {
        return new PolicyField(signature, decision, name, sectionName, category, control, aiAnswer, aiConfidence,
            shownAnswer, aiAnswer, null, 0, 0);
    }

    public boolean review() {
        return reviewAnswer != null;
    }

    /** 감시가 견주는 칸인지. 뺀 칸은 감시하지 않고, 다시 보기가 붙은 칸은 사람의 결정을 기다린다. */
    public boolean watched() {
        return decision != Decision.EXCLUDED && !review();
    }

    /**
     * 감시가 본 AI의 새 답을 기준과 견준 결과. 서명이 같은 칸이 여럿이면 새 답도 여럿이다.
     * 답을 냈는데 기준과 다른 것이 있으면 연속 횟수를 1 더하고, 모두 기준과 같으면 0으로 돌리고,
     * 기준에는 답이 있는데 AI가 무응답이면 그대로 둔다. 통과시킨 칸은 연속 횟수가 차면 다시 보기가 붙는다.
     */
    public PolicyField compared(Collection<ReviewAnswer> fresh) {
        Optional<ReviewAnswer> different = fresh.stream()
            .filter(ReviewAnswer::answered)
            .filter(answer -> !answer.equals(watchAnswer))
            .min(ReviewAnswer.ORDER);
        if (different.isPresent()) {
            return mismatched(different.get());
        }
        if (fresh.stream().allMatch(watchAnswer::equals)) {
            return counted(0, null);
        }
        return this;
    }

    /** 채우지 않는 칸에서 AI가 연속으로 다른 답을 내 결정을 풀어야 하는지. */
    public boolean released() {
        return decision == Decision.UNFILLED && mismatches >= MISMATCH_LIMIT;
    }

    /**
     * 다시 볼 칸을 사람이 그대로 통과시킨 결과. 응답에 나가는 답과 보정에 넣는 AI 자리의 답은 그대로 두고,
     * 감시가 견주는 기준만 사람이 본 AI의 새 답으로 바꿔 같은 차이로 다시 알리지 않게 한다.
     */
    public PolicyField keptAfterReview() {
        return with(decision, reviewAnswer, null, 0, skippedAlone);
    }

    /** 다시 볼 칸을 사람이 뺀 결과. 뺀 칸은 감시하지 않는다. */
    public PolicyField excludedAfterReview() {
        return with(Decision.EXCLUDED, watchAnswer, null, 0, skippedAlone);
    }

    /** 이 칸만 사용자의 검토에서 빠진 횟수를 더한다. 통과시킨 칸만 센다. */
    public PolicyField skipped(int times) {
        if (times == 0 || decision != Decision.APPROVED) {
            return this;
        }
        return with(decision, watchAnswer, reviewAnswer, mismatches, skippedAlone + times);
    }

    /** 칸 매칭이 읽는 결정으로 바꾼다. 저장된 답을 이 버전이 읽지 못하면 예외가 난다. */
    public FieldDecision toDecision() {
        return new FieldDecision(decision, aiAnswer.toFieldAnswer(), aiConfidence, shownAnswer.toFieldAnswer());
    }

    private PolicyField mismatched(ReviewAnswer fresh) {
        int next = mismatches + 1;
        if (decision == Decision.APPROVED && next >= MISMATCH_LIMIT) {
            return counted(next, fresh);
        }
        return counted(next, null);
    }

    private PolicyField counted(int nextMismatches, ReviewAnswer nextReviewAnswer) {
        if (nextMismatches == mismatches && nextReviewAnswer == null) {
            return this;
        }
        return with(decision, watchAnswer, nextReviewAnswer, nextMismatches, skippedAlone);
    }

    /** 칸의 신원과 두 답은 그대로 두고 결정과 감시 상태만 바꾼 칸. */
    private PolicyField with(
        Decision nextDecision,
        ReviewAnswer nextWatchAnswer,
        ReviewAnswer nextReviewAnswer,
        int nextMismatches,
        long nextSkippedAlone
    ) {
        return new PolicyField(signature, nextDecision, name, sectionName, category, control, aiAnswer, aiConfidence,
            shownAnswer, nextWatchAnswer, nextReviewAnswer, nextMismatches, nextSkippedAlone);
    }
}
