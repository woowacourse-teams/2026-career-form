package com.careerform.formanalysis.generic.field.domain.signature;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import com.careerform.formanalysis.common.domain.SectionCategories;
import com.careerform.formanalysis.common.masking.RawLabelMask;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Section;
import com.careerform.formanalysis.generic.field.domain.GenericProfileSemantics;

/**
 * 섹션을 모델 공급자에 보일 때의 문맥. 분석기의 질문과 칸 서명이 같은 값을 쓴다.
 *
 * @param confirmed 범주가 프로필 범주 하나로 확정됐는지
 * @param extended 확정된 범주의 구조 어휘를 칸 라벨에 더해 보는지
 * @param provider 공급자에 보내는 섹션 문맥(가린 제목, 확정된 범주, 상위 섹션의 가린 제목)
 */
public record SectionContext(boolean confirmed, boolean extended, Map<String, Object> provider) {

    private static final String LABEL = "label";

    public static SectionContext of(Section section, Section parent, SectionCategories categories) {
        String category = section.category();
        boolean confirmed = categories.contains(category)
            && !SectionCategories.MIXED.equals(category)
            && !SectionCategories.ABSTAIN.equals(category);
        Map<String, Object> provider = new LinkedHashMap<>();
        text(provider, section.displayName());
        if (confirmed) {
            provider.put("category", category);
        }
        if (parent != null) {
            Map<String, Object> parentContext = new LinkedHashMap<>();
            text(parentContext, parent.displayName());
            provider.put("parent", parentContext);
        }
        boolean extended = confirmed && GenericProfileSemantics.extendsVocabulary(category);
        return new SectionContext(confirmed, extended, Collections.unmodifiableMap(provider));
    }

    private static void text(Map<String, Object> target, String raw) {
        String safe = RawLabelMask.mask(raw);
        if (safe != null) {
            target.put(LABEL, safe);
        }
    }
}
