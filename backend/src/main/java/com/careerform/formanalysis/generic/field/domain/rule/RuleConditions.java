package com.careerform.formanalysis.generic.field.domain.rule;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.FieldCandidate;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Section;
import com.careerform.formanalysis.generic.field.domain.FieldMapping;

/** 범용 칸 보정 규칙이 함께 쓰는 판단. */
public final class RuleConditions {

    private RuleConditions() {
    }

    public static List<FieldCandidate> allFields(Section section) {
        List<FieldCandidate> candidates = new ArrayList<>(section.fields());
        if (section.items() != null) {
            section.items().forEach(item -> candidates.addAll(item.fields()));
        }
        return candidates;
    }

    public static boolean abstained(FieldMapping mapping) {
        return mapping != null && mapping.profileFieldKey() == null && mapping.binding() == null
            && mapping.reason() == null;
    }

    public static boolean sameRow(FieldCandidate first, FieldCandidate second) {
        return Objects.equals(first.repeat(), second.repeat());
    }
}
