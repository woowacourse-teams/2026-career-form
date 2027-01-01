package com.careerform.formanalysis.generic.field.domain.signature;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.common.domain.SectionCategories;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.FieldCandidate;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Item;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.RepeatContext;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Section;

/**
 * 한 사이트 안에서 칸 하나를 가리키는 칸 서명을 만든다.
 *
 * <p>재료는 모델 공급자에 보내는 내용과 같다: 섹션의 문맥, 칸의 생김새, 섹션의 모양, 생김새가 같은 칸 가운데 순번.
 * 그래서 서명이 같은 칸은 공급자가 같은 질문을 받는다. 반복 줄의 수와 줄 번호, 요청마다 달라지는 식별자,
 * host와 공고 주소는 넣지 않는다. 재료 글자는 해시에만 쓰고 버린다.
 *
 * <p>재료를 바꾸면 저장된 정책의 서명과 어긋나 정책이 답하지 않게 된다.
 */
@RequiredArgsConstructor
public final class FieldSignatures {

    private static final String VERSION = "v1";
    private static final String DIRECT_ROW = "";
    private static final String LIST_SEPARATOR = "\u0003";

    private final SectionCategories categories;

    /** 요청의 칸마다 서명을 만든다. 키는 candidateId이고 순서는 요청의 칸 순서다. */
    public Map<String, String> of(GenericFieldsRequest request) {
        Map<String, Section> sectionsById = new HashMap<>();
        request.sections().forEach(section -> sectionsById.put(section.sectionId(), section));
        Map<String, String> signatures = new LinkedHashMap<>();
        for (Section section : request.sections()) {
            signatures.putAll(ofSection(section, sectionsById.get(section.parentSectionId())));
        }
        return signatures;
    }

    private Map<String, String> ofSection(Section section, Section parent) {
        SectionContext context = SectionContext.of(section, parent, categories);
        List<Row> rows = rows(section, context.extended());
        String sectionPart = SignatureHash.hex(
            context.provider().toString(),
            String.valueOf(section.category()),
            String.valueOf(section.recordSectionId()),
            shapeOf(rows));
        Map<String, String> signatures = new LinkedHashMap<>();
        for (Row row : rows) {
            signatures.putAll(row.signatures(sectionPart));
        }
        return signatures;
    }

    /** 직접 칸은 반복 줄마다, 반복 항목은 항목마다 한 줄로 묶는다. 묶음의 순서는 요청의 칸 순서다. */
    private static List<Row> rows(Section section, boolean extended) {
        Map<String, Row> directRows = new LinkedHashMap<>();
        for (FieldCandidate field : section.fields()) {
            directRows.computeIfAbsent(rowKey(field.repeat()), key -> Row.of(DIRECT_ROW)).add(field, extended);
        }
        List<Row> rows = new ArrayList<>(directRows.values());
        if (section.items() == null) {
            return rows;
        }
        for (Item item : section.items()) {
            Row row = Row.of(FieldAppearance.ofRow(item, extended));
            item.fields().forEach(field -> row.add(field, extended));
            rows.add(row);
        }
        return rows;
    }

    private static String rowKey(RepeatContext repeat) {
        if (repeat == null) {
            return DIRECT_ROW;
        }
        return repeat.groupId() + LIST_SEPARATOR + repeat.rowIndex();
    }

    /** 섹션의 모양: 서로 다른 칸 생김새와 서로 다른 줄 모양. 같은 줄이 몇 번 반복되는지는 담지 않는다. */
    private static String shapeOf(List<Row> rows) {
        TreeSet<String> appearances = new TreeSet<>();
        TreeSet<String> rowShapes = new TreeSet<>();
        for (Row row : rows) {
            appearances.addAll(row.appearances);
            rowShapes.add(row.shape);
        }
        return String.join(LIST_SEPARATOR, appearances) + LIST_SEPARATOR + LIST_SEPARATOR
            + String.join(LIST_SEPARATOR, rowShapes);
    }

    /** 한 줄에 놓인 칸들. 생김새가 같은 칸은 줄 안에서 놓인 순서로 가린다. */
    private static final class Row {

        private final String shape;
        private final List<String> candidateIds = new ArrayList<>();
        private final List<String> appearances = new ArrayList<>();

        private Row(String shape) {
            this.shape = shape;
        }

        private static Row of(String shape) {
            return new Row(shape);
        }

        private void add(FieldCandidate field, boolean extended) {
            candidateIds.add(field.candidateId());
            appearances.add(FieldAppearance.of(field, extended));
        }

        private Map<String, String> signatures(String sectionPart) {
            Map<String, Integer> seen = new HashMap<>();
            Map<String, String> signatures = new LinkedHashMap<>();
            for (int index = 0; index < candidateIds.size(); index++) {
                String appearance = appearances.get(index);
                int ordinal = seen.merge(appearance, 1, Integer::sum);
                signatures.put(candidateIds.get(index),
                    SignatureHash.hex(VERSION, sectionPart, shape, appearance, String.valueOf(ordinal)));
            }
            return signatures;
        }
    }
}
