package com.careerform.formanalysis.infrastructure.ai.jev.resolver;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Stream;

/** 요청의 섹션 ID를 모델에 보내는 별칭(section_0, section_1, ...)으로 바꾸고 섹션 설명을 만든다. */
public final class JevSections {

    private final Map<String, String> aliases = new LinkedHashMap<>();

    public JevSections(Stream<String> sectionIds) {
        sectionIds.forEach(id -> aliases.put(id, "section_" + aliases.size()));
    }

    public String alias(String sectionId) {
        return aliases.get(sectionId);
    }

    /** 정제한 제목과 상위 섹션 별칭만 담는다. */
    public Map<String, Object> context(String sanitizedLabel, String parentSectionId) {
        Map<String, Object> context = new LinkedHashMap<>();
        if (sanitizedLabel != null) {
            context.put("label", sanitizedLabel);
        }
        String parent = aliases.get(parentSectionId);
        if (parent != null) {
            context.put("parentSectionId", parent);
        }
        return context;
    }
}
