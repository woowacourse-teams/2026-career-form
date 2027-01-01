package com.careerform.formanalysis.generic.field.domain.signature;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

import com.careerform.formanalysis.common.masking.RawLabelMask;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.FieldCandidate;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Item;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.SemanticContext;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.SemanticLabel;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.SemanticSource;
import com.careerform.formanalysis.generic.field.domain.GenericProfileSemantics;

/**
 * 칸 하나를 모델 공급자에 보일 때의 비식별 생김새. 분석기의 질문과 칸 서명이 같은 값을 쓰므로,
 * 생김새가 같은 칸은 공급자에게 같은 칸으로 보인다.
 */
public final class FieldAppearance {

    private static final int NO_ROW = -1;
    private static final String REPEAT = "repeat";
    private static final String ROW_SEPARATOR = "\u0001";
    private static final Pattern HONG_FAMILY_FIRST =
        Pattern.compile("(?<![a-z])hong\\s*,?\\s*gil[\\s-]?dong(?![a-z])");
    private static final Pattern HONG_GIVEN_FIRST =
        Pattern.compile("(?<![a-z])gil[\\s-]?dong\\s*,?\\s*hong(?![a-z])");

    private FieldAppearance() {
    }

    /** 공급자에 보내는 칸 관찰값. row가 0 이상이면 반복 줄의 번호를 함께 담는다. */
    public static Map<String, Object> observation(FieldCandidate field, int row, boolean extended) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (row >= 0) {
            result.put("rowIndex", row);
        }
        put(result, "label", GenericProfileSemantics.project(field.displayName(), extended));
        put(result, "placeholder", GenericProfileSemantics.project(field.placeholder(), extended));
        String orderEvidence = englishNameOrderEvidence(field);
        if (orderEvidence != null) {
            result.put("englishNameOrderEvidence", orderEvidence);
        }
        result.put("element", field.element());
        result.put("control", field.control());
        result.put("visibility", field.visibility());
        SemanticContext context = field.semanticContext();
        if (context != null) {
            if (context.labels() != null) {
                List<String> labels = context.labels().stream()
                    .map(label -> GenericProfileSemantics.project(label.text(), extended))
                    .filter(Objects::nonNull).distinct().toList();
                if (!labels.isEmpty()) {
                    result.put("labels", labels);
                    result.put("labelSources", context.labels().stream()
                        .filter(label -> GenericProfileSemantics.project(label.text(), extended) != null)
                        .map(SemanticLabel::source).distinct().toList());
                }
            }
            if (context.inputType() != null) {
                result.put("inputType", context.inputType());
            }
            if (context.inputMode() != null) {
                result.put("inputMode", context.inputMode());
            }
            if (context.autocomplete() != null) {
                result.put("autocomplete", context.autocomplete());
            }
            if (context.required() != null) {
                result.put("required", context.required());
            }
            if (context.multiple() != null) {
                result.put("multiple", context.multiple());
            }
            if (context.maxLength() != null) {
                result.put("maxLength", context.maxLength());
            }
            if (context.repeat() != null) {
                result.put(REPEAT, Map.of("rowIndex", context.repeat().rowIndex()));
            }
        }
        if (field.options() != null) {
            result.put("options", field.options().stream()
                .map(option -> RawLabelMask.mask(option.displayName()))
                .filter(Objects::nonNull).distinct().toList());
        }
        return result;
    }

    /** 줄 번호를 뺀 칸의 생김새. */
    public static String of(FieldCandidate field, boolean extended) {
        Map<String, Object> observation = observation(field, NO_ROW, extended);
        observation.remove(REPEAT);
        return observation.toString();
    }

    /** 줄 번호와 후보 id를 뺀 반복 줄의 모양. 같으면 같은 구조의 반복 줄로 본다. */
    public static String ofRow(Item item, boolean extended) {
        List<String> parts = new ArrayList<>();
        parts.add(String.valueOf(item.itemGroupId()));
        for (FieldCandidate field : item.fields()) {
            parts.add(of(field, extended));
        }
        return String.join(ROW_SEPARATOR, parts);
    }

    /**
     * Preserve only explicit, complete fixed ordering statements, never their raw text or arbitrary token order.
     * Without such a statement, the standard Hong Gildong example shown in one order is that order; mixed orders
     * conflict and any other example name is no evidence.
     */
    private static String englishNameOrderEvidence(FieldCandidate field) {
        List<String> statements = new ArrayList<>();
        statements.add(field.displayName());
        statements.add(field.placeholder());
        if (field.semanticContext() != null && field.semanticContext().labels() != null) {
            field.semanticContext().labels().stream()
                .filter(label -> label.source() != SemanticSource.LEGEND
                    && label.source() != SemanticSource.SECTION_HEADING)
                .forEach(label -> statements.add(label.text()));
        }
        Set<String> orders = new HashSet<>();
        Set<String> examples = new HashSet<>();
        for (String statement : statements) {
            if (statement == null) {
                continue;
            }
            String normalized = Normalizer.normalize(statement, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
            String wrapper = "(?:(?:english )?full name(?:\\s*:\\s*|\\s*\\(\\s*))?";
            if (normalized.matches(wrapper
                + "(?:given name then family name|given name first,? family name last)\\)?")) {
                orders.add("GIVEN_FIRST");
            }
            else if (normalized.matches(wrapper
                + "(?:family name then given name|family name first,? given name last)\\)?")) {
                orders.add("FAMILY_FIRST");
            }
            if (HONG_FAMILY_FIRST.matcher(normalized).find()) {
                examples.add("FAMILY_FIRST");
            }
            if (HONG_GIVEN_FIRST.matcher(normalized).find()) {
                examples.add("GIVEN_FIRST");
            }
        }
        Set<String> evidence = orders.isEmpty() ? examples : orders;
        return evidence.size() > 1 ? "CONFLICT" : evidence.stream().findFirst().orElse(null);
    }

    private static void put(Map<String, Object> target, String key, String safe) {
        if (safe != null) {
            target.put(key, safe);
        }
    }
}
