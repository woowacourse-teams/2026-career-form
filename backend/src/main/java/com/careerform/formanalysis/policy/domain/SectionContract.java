package com.careerform.formanalysis.policy.domain;

import java.util.HashSet;
import java.util.Objects;
import java.util.List;
import java.util.Set;

import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.FieldCandidate;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.RepeatContext;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest.ActionCandidate;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest.Item;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.ActionStructure;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.FieldStructure;

/** Native section wire structure. DOM selectors and codes remain in browserPolicy. */
public record SectionContract(
    String sectionId,
    String parentSectionId,
    String itemGroupId,
    int maxRows,
    int maxFields,
    Set<String> anchors,
    List<FieldStructure> fields,
    List<ActionStructure> actions,
    boolean enabled,
    ExcludedRow excludedRow
) {
    public record ExcludedRow(String name, String reason) { }

    public SectionContract(
        String sectionId,
        String parentSectionId,
        String itemGroupId,
        int maxRows,
        int maxFields,
        Set<String> anchors,
        List<FieldStructure> fields,
        List<ActionStructure> actions,
        boolean enabled
    ) {
        this(sectionId, parentSectionId, itemGroupId, maxRows, maxFields, anchors, fields, actions, enabled, null);
    }

    public SectionContract {
        if (sectionId == null || sectionId.isBlank() || maxRows < 1 || maxRows > 32 || maxFields < 1 || maxFields > 64
            || fields == null || fields.isEmpty() || fields.size() > maxFields || anchors == null || actions == null
            || actions.size() > 2 || itemGroupId == null && !actions.isEmpty()
            || fields.stream().map(FieldStructure::structuralName).distinct().count() != fields.size()
            || !fields.stream().map(FieldStructure::structuralName).toList().containsAll(anchors)) {
            throw new IllegalArgumentException("Invalid section contract");
        }
        if (excludedRow != null && (!"hplace-mrs2-foreignExam".equals(sectionId)
            || !"hplace.mrs2.foreignExam.languageExamName".equals(excludedRow.name())
            || !"입력 불가(인증 시험 — 사용자 처리)".equals(excludedRow.reason()))) {
            throw new IllegalArgumentException("Invalid excluded row contract");
        }
        fields = List.copyOf(fields);
        actions = List.copyOf(actions);
        anchors = Set.copyOf(anchors);
    }

    /** 필드 분석 요청의 섹션이 이 계약의 구조와 맞는지 본다. 본 후보와 행 id를 ids에 모은다. */
    public boolean matchesFields(FieldsAnalysisRequest.Section section, Set<String> candidateIds, Set<String> itemIds) {
        return fields(this, section, candidateIds, itemIds);
    }

    /** 준비 분석 요청의 섹션이 이 계약의 구조와 맞는지 본다. 본 후보 id를 ids에 모은다. */
    public boolean matchesPreparation(PreparationAnalysisRequest.Section section, Set<String> ids) {
        return preparation(this, section, ids);
    }


    private static boolean fields(
        SectionContract contract,
        FieldsAnalysisRequest.Section section,
        Set<String> candidateIds,
        Set<String> itemIds
    ) {
        if (!Objects.equals(contract.parentSectionId(), section.parentSectionId())) return false;
        if (contract.itemGroupId() == null) {
            return (section.items() == null || section.items().isEmpty())
                && fieldSet(contract, section.fields(), candidateIds, null, 0, 0);
        }
        if (!section.fields().isEmpty()) return false;
        List<FieldsAnalysisRequest.Item> items = section.items();
        if (items == null || items.isEmpty() || items.size() > contract.maxRows()) return false;
        for (int i = 0; i < items.size(); i++) {
            FieldsAnalysisRequest.Item item = items.get(i);
            if (!itemIds.add(item.itemId()) || !contract.itemGroupId().equals(item.itemGroupId())
                || !fieldSet(contract, item.fields(), candidateIds, item.itemGroupId(), i, items.size())) return false;
        }
        return true;
    }

    private static boolean fieldSet(
        SectionContract c,
        List<FieldCandidate> fields,
        Set<String> ids,
        String group,
        int index,
        int count
    ) {
        if (fields.isEmpty() || fields.size() > c.maxFields()) return false;
        boolean excluded = c.excludedRow() != null && fields.size() == 1 && Boolean.TRUE.equals(fields.getFirst().inert())
            && c.excludedRow().name().equals(fields.getFirst().domName())
            && c.excludedRow().reason().equals(fields.getFirst().displayName());
        Set<String> names = new HashSet<>();
        for (FieldCandidate f : fields) {
            FieldStructure rule =
                c.fields().stream().filter(r -> r.structuralName().equals(f.domName())).findFirst().orElse(null);
            if (rule == null || !names.add(f.domName()) || !ids.add(f.candidateId()) || !Objects.equals(f.domName(), f.domId())
                || rule.element() != f.element() || rule.control() != f.control()
                || f.visibility() != FieldsAnalysisRequest.Visibility.VISIBLE || Boolean.TRUE.equals(f.disabled())
                || Boolean.TRUE.equals(f.readonly()) || c.enabled() && Boolean.TRUE.equals(f.inert()) && !excluded) return false;
            RepeatContext repeat = f.repeat();
            if (group == null && repeat != null || group != null && (repeat == null || !group.equals(repeat.groupId())
                || !Integer.valueOf(index).equals(repeat.rowIndex()) || !Integer.valueOf(count).equals(repeat.rowCount()))) return false;
        }
        return names.containsAll(c.anchors());
    }

    private static boolean preparation(SectionContract c, PreparationAnalysisRequest.Section s, Set<String> ids) {
        if (!Objects.equals(c.parentSectionId(), s.parentSectionId()) || s.actionCandidates().size()>1
            || !c.enabled() && (!s.actionCandidates().isEmpty() || s.items()!=null && !s.items().isEmpty())) return false;
        if(!s.actionCandidates().stream().allMatch(a->action(c,a,ids,0))) return false;
        if(s.items()==null) return true;
        if(c.actions().size()!=2 || s.items().size()>c.maxRows()) return false;
        Set<String> items=new HashSet<>();
        for(Item item:s.items()) {
            if(!items.add(item.itemId()) || item.actionCandidates().size()!=1) return false;
            ActionCandidate a=item.actionCandidates().getFirst();
            int index=c.actions().get(1).structuralNames().indexOf(a.domId());
            if(index<0 || !item.itemId().equals(c.sectionId()+"-item-"+index) || !action(c,a,ids,1)) return false;
        }
        return true;
    }

    private static boolean action(SectionContract c, ActionCandidate a,Set<String> ids,int index) {
        return c.actions().size()>index && ids.add(a.candidateId()) && a.visibility()==PreparationAnalysisRequest.Visibility.VISIBLE
            && !Boolean.TRUE.equals(a.disabled()) && !Boolean.TRUE.equals(a.inert()) && !Boolean.TRUE.equals(a.readonly())
            && c.actions().get(index).structuralNames().contains(a.domId()) && c.actions().get(index).element()==a.element()
            && c.actions().get(index).control()==a.control() && a.domName()==null;
    }
}
