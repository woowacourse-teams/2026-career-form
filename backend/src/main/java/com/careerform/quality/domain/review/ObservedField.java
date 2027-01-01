package com.careerform.quality.domain.review;

import java.util.List;
import java.util.Objects;

/**
 * 사이트 관측에 쌓인 칸 하나.
 *
 * @param signature 칸 서명
 * @param name 정해진 낱말로 바꾼 칸 이름. 만들 수 없으면 빈 글자다
 * @param sectionName 정해진 낱말로 바꾼 섹션 이름
 * @param category 섹션 범주
 * @param control 칸의 종류
 * @param seen 이 칸이 관측된 요청 수
 * @param minConfidence 관측된 AI 확신도의 최솟값
 * @param aiAnswers AI 자리의 답(보정 전)별 횟수
 * @param shownAnswers 응답에 나간 답별 횟수
 */
public record ObservedField(
    String signature,
    String name,
    String sectionName,
    String category,
    String control,
    long seen,
    double minConfidence,
    List<AnswerCount> aiAnswers,
    List<AnswerCount> shownAnswers
) {

    private static final long CANDIDATE_SEEN = 2;

    public ObservedField {
        Objects.requireNonNull(signature);
        name = name == null ? "" : name;
        sectionName = sectionName == null ? "" : sectionName;
        aiAnswers = aiAnswers == null ? List.of() : List.copyOf(aiAnswers);
        shownAnswers = shownAnswers == null ? List.of() : List.copyOf(shownAnswers);
    }

    /** 2회 이상 관측됐고 두 답이 모든 관측에서 한 가지였으며 이름이 있는 칸만 사람에게 보인다. */
    public boolean candidate() {
        return seen >= CANDIDATE_SEEN && aiAnswers.size() == 1 && shownAnswers.size() == 1 && !name.isEmpty();
    }
}
