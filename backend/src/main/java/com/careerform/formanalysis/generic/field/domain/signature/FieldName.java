package com.careerform.formanalysis.generic.field.domain.signature;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import com.careerform.formanalysis.common.masking.ProviderSemanticSanitizer;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.FieldCandidate;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.SemanticLabel;

/**
 * 저장해도 되는 칸 이름과 섹션 이름. 화면 글자를 그대로 두지 않고 정해진 낱말로 바꾼 표현만 남긴다.
 * 화면 글자에는 지원자가 적은 값이 섞일 수 있다.
 */
public final class FieldName {

    private static final String NONE = "";

    private FieldName() {
    }

    /** 표시 이름, 다른 라벨, 안내문 순서로 정해진 낱말을 찾는다. 없으면 빈 이름이다. */
    public static String of(FieldCandidate field) {
        return texts(field).stream()
            .map(ProviderSemanticSanitizer::sanitize)
            .filter(Objects::nonNull)
            .findFirst()
            .orElse(NONE);
    }

    public static String ofSection(String displayName) {
        String name = ProviderSemanticSanitizer.sanitize(displayName);
        return name == null ? NONE : name;
    }

    private static List<String> texts(FieldCandidate field) {
        List<String> texts = new ArrayList<>();
        texts.add(field.displayName());
        if (field.semanticContext() != null && field.semanticContext().labels() != null) {
            field.semanticContext().labels().stream().map(SemanticLabel::text).forEach(texts::add);
        }
        texts.add(field.placeholder());
        return texts;
    }
}
