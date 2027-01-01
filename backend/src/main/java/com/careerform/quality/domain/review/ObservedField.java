package com.careerform.quality.domain.review;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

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

    /** 처음 보인 칸. */
    public static ObservedField first(Sighting sighting) {
        return new ObservedField(sighting.signature(), sighting.name(), sighting.sectionName(), sighting.category(),
            sighting.control(), 1, sighting.minConfidence(), counted(List.of(), sighting.aiAnswers()),
            counted(List.of(), sighting.shownAnswers()));
    }

    /** 요청 하나에서 다시 보인 칸. 요청 하나는 한 번만 세고 답은 가짓수마다 한 번씩 센다. */
    public ObservedField seenAgain(Sighting sighting) {
        return new ObservedField(signature, name, sectionName, category, control, seen + 1,
            Math.min(minConfidence, sighting.minConfidence()), counted(aiAnswers, sighting.aiAnswers()),
            counted(shownAnswers, sighting.shownAnswers()));
    }

    /** 2회 이상 관측됐고 두 답이 모든 관측에서 한 가지였으며 이름이 있는 칸만 사람에게 보인다. */
    public boolean candidate() {
        return seenEnough() && answeredOneWay() && named();
    }

    private boolean seenEnough() {
        return seen >= CANDIDATE_SEEN;
    }

    /** AI 자리의 답과 응답에 나간 답이 모든 관측에서 한 가지였는지. */
    private boolean answeredOneWay() {
        return aiAnswers.size() == 1 && shownAnswers.size() == 1;
    }

    private boolean named() {
        return !name.isEmpty();
    }

    private static List<AnswerCount> counted(List<AnswerCount> current, Set<ReviewAnswer> seenNow) {
        List<AnswerCount> next = new ArrayList<>();
        for (AnswerCount count : current) {
            long added = seenNow.contains(count.answer()) ? 1 : 0;
            next.add(AnswerCount.of(count.answer(), count.count() + added));
        }
        seenNow.stream()
            .filter(answer -> current.stream().noneMatch(count -> count.answer().equals(answer)))
            .sorted(ReviewAnswer.ORDER)
            .forEach(answer -> next.add(AnswerCount.of(answer, 1)));
        return next;
    }
}
