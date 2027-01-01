package com.careerform.quality.domain.review;

/**
 * 저장하는 답 하나. 프로필 항목 이름, 조합 방식, 추론 표시를 글자로 둔다. 값이 모두 없으면 무응답이다.
 *
 * @param key 프로필 항목 이름
 * @param binding 조합 방식(`NAME:<방식>`, `DATE_PART:<부분>`)
 * @param inference 응답에 붙은 추론 표시
 */
public record ReviewAnswer(String key, String binding, String inference) {

    public static final ReviewAnswer NONE = new ReviewAnswer(null, null, null);

    public static ReviewAnswer of(String key, String binding, String inference) {
        return new ReviewAnswer(key, binding, inference);
    }

    public boolean answered() {
        return key != null || binding != null;
    }
}
