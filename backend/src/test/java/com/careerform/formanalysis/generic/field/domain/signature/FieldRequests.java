package com.careerform.formanalysis.generic.field.domain.signature;

import java.util.List;

import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.FieldCandidate;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.FormControl;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.FormElement;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Item;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Option;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.RepeatContext;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Section;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.SemanticContext;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.SemanticLabel;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.SemanticSource;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Site;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Visibility;

/** 테스트에서 범용 칸 매칭 요청을 짧게 만든다. 값은 모두 가짜다. */
public final class FieldRequests {

    public static final String HOST = "careers.example.test";
    public static final String PATH = "/apply";

    private FieldRequests() {
    }

    public static GenericFieldsRequest request(Section... sections) {
        return request(HOST, PATH, sections);
    }

    public static GenericFieldsRequest request(String host, String path, Section... sections) {
        return new GenericFieldsRequest(2, "snapshot-" + host + path, new Site(host, path), List.of(sections));
    }

    public static Section section(String sectionId, String title, String category, FieldCandidate... fields) {
        return new Section(sectionId, null, title, List.of(fields), null, category, null);
    }

    public static Section sectionWithItems(String sectionId, String title, String category, Item... items) {
        return new Section(sectionId, null, title, List.of(), List.of(items), category, null);
    }

    public static Section childSection(String sectionId, String parentSectionId, String title, String category,
        String recordSectionId, FieldCandidate... fields) {
        return new Section(sectionId, parentSectionId, title, List.of(fields), null, category, recordSectionId);
    }

    public static Item item(String itemId, String itemGroupId, FieldCandidate... fields) {
        return new Item(itemId, List.of(fields), itemGroupId);
    }

    public static FieldCandidate text(String candidateId, String label) {
        return new FieldCandidate(candidateId, FormElement.INPUT, FormControl.TEXT, Visibility.VISIBLE, label,
            null, null, null, null, null, null, null, null, null);
    }

    public static FieldCandidate textWithDom(String candidateId, String label, String domId, String domName,
        String containerId) {
        return new FieldCandidate(candidateId, FormElement.INPUT, FormControl.TEXT, Visibility.VISIBLE, label,
            domId, domName, null, null, null, null, null, null, containerId);
    }

    public static FieldCandidate textWithPlaceholder(String candidateId, String label, String placeholder) {
        return new FieldCandidate(candidateId, FormElement.INPUT, FormControl.TEXT, Visibility.VISIBLE, label,
            null, null, placeholder, null, null, null, null, null, null);
    }

    public static FieldCandidate select(String candidateId, String label, String... options) {
        List<Option> choices = new java.util.ArrayList<>();
        for (int index = 0; index < options.length; index++) {
            choices.add(new Option("option-" + index, options[index]));
        }
        return new FieldCandidate(candidateId, FormElement.SELECT, FormControl.SELECT, Visibility.VISIBLE, label,
            null, null, null, null, null, null, choices, null, null);
    }

    /** 섹션의 직접 칸으로 온 반복 줄의 칸. groupId와 줄 번호, 줄 수는 요청마다 달라질 수 있는 값이다. */
    public static FieldCandidate rowText(String candidateId, String label, String groupId, int row, int rows) {
        return new FieldCandidate(candidateId, FormElement.INPUT, FormControl.TEXT, Visibility.VISIBLE, label,
            null, null, null, null, null, null, null,
            new SemanticContext(null, null, null, null, null, null, null, new RepeatContext(groupId, row, rows)),
            null);
    }

    public static FieldCandidate labelled(String candidateId, String label, SemanticSource source, String text) {
        return new FieldCandidate(candidateId, FormElement.INPUT, FormControl.TEXT, Visibility.VISIBLE, label,
            null, null, null, null, null, null, null,
            new SemanticContext(List.of(new SemanticLabel(source, text)), null, null, null, null, null, null, null),
            null);
    }
}
