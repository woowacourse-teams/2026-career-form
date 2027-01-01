package com.careerform.formanalysis.generic.field.domain.sitepolicy;

import com.careerform.formanalysis.generic.field.domain.binding.Binding;
import com.careerform.formanalysis.generic.field.domain.decision.Inference;

/**
 * 칸 하나의 답. 프로필 항목 이름과 조합 방식이 모두 없으면 무응답이다.
 *
 * @param profileFieldKey 프로필 항목 이름. 이름 조합 답에는 없다
 * @param binding 이름 조합 방식이나 날짜에서 맡은 부분
 * @param inference 응답에 붙는 추론 표시. AI 자리의 답에는 없다
 */
public record FieldAnswer(String profileFieldKey, Binding binding, Inference inference) {

    public static final FieldAnswer NONE = new FieldAnswer(null, null, null);

    public static FieldAnswer of(String profileFieldKey, Binding binding, Inference inference) {
        return new FieldAnswer(profileFieldKey, binding, inference);
    }

    public boolean answered() {
        return profileFieldKey != null || binding != null;
    }
}
