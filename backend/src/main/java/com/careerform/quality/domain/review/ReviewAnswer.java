package com.careerform.quality.domain.review;

import java.util.Comparator;

import com.careerform.formanalysis.common.domain.binding.DerivedRecipe;
import com.careerform.formanalysis.generic.field.domain.binding.Binding;
import com.careerform.formanalysis.generic.field.domain.binding.DatePart;
import com.careerform.formanalysis.generic.field.domain.binding.DatePartBinding;
import com.careerform.formanalysis.generic.field.domain.binding.NameBinding;
import com.careerform.formanalysis.generic.field.domain.decision.Inference;
import com.careerform.formanalysis.generic.field.domain.sitepolicy.FieldAnswer;

/**
 * 저장하는 답 하나. 프로필 항목 이름, 조합 방식, 추론 표시를 글자로 둔다. 값이 모두 없으면 무응답이다.
 *
 * @param key 프로필 항목 이름
 * @param binding 조합 방식(`NAME:<방식>`, `DATE_PART:<부분>`)
 * @param inference 응답에 붙은 추론 표시
 */
public record ReviewAnswer(String key, String binding, String inference) {

    public static final ReviewAnswer NONE = new ReviewAnswer(null, null, null);

    /** 답 목록을 늘 같은 차례로 적기 위한 순서. 무응답이 앞선다. */
    public static final Comparator<ReviewAnswer> ORDER = Comparator
        .comparing(ReviewAnswer::key, Comparator.nullsFirst(Comparator.naturalOrder()))
        .thenComparing(ReviewAnswer::binding, Comparator.nullsFirst(Comparator.naturalOrder()))
        .thenComparing(ReviewAnswer::inference, Comparator.nullsFirst(Comparator.naturalOrder()));

    private static final String NAME = "NAME:";
    private static final String DATE_PART = "DATE_PART:";

    public static ReviewAnswer of(String key, String binding, String inference) {
        return new ReviewAnswer(key, binding, inference);
    }

    public static ReviewAnswer from(FieldAnswer answer) {
        return new ReviewAnswer(answer.profileFieldKey(), text(answer.binding()), text(answer.inference()));
    }

    public FieldAnswer toFieldAnswer() {
        return FieldAnswer.of(key, parsedBinding(), parsedInference());
    }

    public boolean answered() {
        return key != null || binding != null;
    }

    private Binding parsedBinding() {
        if (binding == null) {
            return null;
        }
        if (binding.startsWith(NAME)) {
            return new NameBinding(DerivedRecipe.valueOf(binding.substring(NAME.length())));
        }
        if (binding.startsWith(DATE_PART)) {
            return new DatePartBinding(DatePart.valueOf(binding.substring(DATE_PART.length())));
        }
        throw new IllegalStateException("읽을 수 없는 조합 방식입니다");
    }

    private Inference parsedInference() {
        if (inference == null) {
            return null;
        }
        return Inference.valueOf(inference);
    }

    /** 조합 방식을 저장하는 글자로 바꾼다. 없으면 null이다. */
    public static String text(Binding binding) {
        if (binding == null) {
            return null;
        }
        return switch (binding) {
            case NameBinding name -> NAME + name.recipe().name();
            case DatePartBinding part -> DATE_PART + part.part().name();
        };
    }

    public static String text(Inference inference) {
        if (inference == null) {
            return null;
        }
        return inference.name();
    }
}
