package com.careerform.formanalysis.application.correction;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import com.careerform.formanalysis.api.dto.request.GenericFieldsRequest.FieldCandidate;
import com.careerform.formanalysis.api.dto.request.GenericFieldsRequest.Section;
import com.careerform.formanalysis.infrastructure.llm.ChoiceFieldResolver.Mapping;

/** 범용 칸 보정 규칙이 함께 쓰는 판단. */
public final class GenericMappingSupport {

    private GenericMappingSupport() {
    }

    public static List<FieldCandidate> allFields(Section section) {
        List<FieldCandidate> candidates = new ArrayList<>(section.fields());
        if (section.items() != null) {
            section.items().forEach(item -> candidates.addAll(item.fields()));
        }
        return candidates;
    }

    public static boolean abstained(Mapping mapping) {
        return mapping != null && mapping.profileFieldKey() == null && mapping.binding() == null
            && mapping.reason() == null;
    }

    public static boolean sameRow(FieldCandidate first, FieldCandidate second) {
        return Objects.equals(first.semanticContext() == null ? null : first.semanticContext().repeat(),
            second.semanticContext() == null ? null : second.semanticContext().repeat());
    }
}
