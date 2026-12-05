package com.careerform.formanalysis.generic.field.domain.rule;

import static com.careerform.formanalysis.generic.field.domain.rule.RuleConditions.abstained;
import static com.careerform.formanalysis.generic.field.domain.rule.RuleConditions.sameRow;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.FieldCandidate;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.FormControl;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.FormElement;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.InputType;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.SemanticContext;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.SemanticSource;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Visibility;
import com.careerform.formanalysis.generic.field.domain.FieldMapping;

/** 한 컨테이너의 날짜 두 칸을 기간의 시작과 끝으로 추론한다. */
@RequiredArgsConstructor
public final class PairedDateRule {

    private static final Pattern DATE_EVIDENCE = Pattern.compile(
        "(년\\s*월|연\\s*월|년월일|일자|날짜|기간|\\bdate\\b|y{2,4}[-./ ]?mm|\\bmm\\b|\\bdd\\b)",
        Pattern.CASE_INSENSITIVE);

    private final ProfileFields profileFields;

    public void infer(List<FieldCandidate> fields, Map<String, FieldMapping> mappings, Set<String> inferred) {
        Map<String, List<FieldCandidate>> containers = new LinkedHashMap<>();
        for (FieldCandidate field : fields) {
            if (field.containerId() != null) {
                containers.computeIfAbsent(field.containerId(), ignored -> new ArrayList<>()).add(field);
            }
        }
        for (List<FieldCandidate> pair : containers.values()) {
            if (pair.size() != 2 || pair.stream().anyMatch(field ->
                field.visibility() != Visibility.VISIBLE
                    || !hasDateEvidence(field)
                    || field.element() != FormElement.INPUT
                    || field.control() != FormControl.TEXT)) {
                continue;
            }
            FieldCandidate start = pair.getFirst();
            FieldCandidate end = pair.getLast();
            FieldMapping startMapping = mappings.get(start.candidateId());
            FieldMapping endMapping = mappings.get(end.candidateId());
            if (sameRow(start, end) && abstained(startMapping) && abstained(endMapping)) {
                inferRowDates(fields, pair, mappings, inferred);
                continue;
            }
            if (!sameRow(start, end) || startMapping == null || startMapping.profileFieldKey() != null
                || startMapping.binding() != null || startMapping.reason() != null
                || endMapping == null || endMapping.profileFieldKey() == null
                || endMapping.binding() != null || endMapping.reason() != null
                || !endMapping.profileFieldKey().endsWith(".endDate")) {
                continue;
            }
            String endKey = endMapping.profileFieldKey();
            String startKey = endKey.substring(0, endKey.length() - "endDate".length()) + "startDate";
            if (!profileFields.contains(startKey) || fields.stream().anyMatch(field ->
                sameRow(start, field) && mappings.containsKey(field.candidateId())
                    && startKey.equals(mappings.get(field.candidateId()).profileFieldKey()))) {
                continue;
            }
            mappings.put(start.candidateId(),
                new FieldMapping(startKey, endMapping.confidence(), endMapping.categoryConfirmed(), null));
            inferred.add(start.candidateId());
        }
    }

    /** 두 날짜가 모두 기권하면 같은 행의 다른 매핑이 한 항목 묶음으로만 모일 때 그 묶음의 기간으로 본다. */
    private void inferRowDates(
        List<FieldCandidate> fields,
        List<FieldCandidate> pair,
        Map<String, FieldMapping> mappings,
        Set<String> inferred
    ) {
        FieldCandidate start = pair.getFirst();
        Set<String> prefixes = new HashSet<>();
        int siblings = 0;
        double confidence = 1.0;
        boolean confirmed = true;
        for (FieldCandidate field : fields) {
            FieldMapping mapping = mappings.get(field.candidateId());
            if (pair.contains(field) || !sameRow(start, field) || mapping == null
                || mapping.profileFieldKey() == null) {
                continue;
            }
            String key = mapping.profileFieldKey();
            prefixes.add(key.substring(0, key.lastIndexOf('.') + 1));
            if (key.endsWith(".startDate") || key.endsWith(".endDate")) {
                return;
            }
            siblings++;
            confidence = Math.min(confidence, mapping.confidence());
            confirmed &= mapping.categoryConfirmed();
        }
        if (siblings < 2 || prefixes.size() != 1) {
            return;
        }
        String prefix = prefixes.iterator().next();
        if (!profileFields.contains(prefix + "startDate")
            || !profileFields.contains(prefix + "endDate")) {
            return;
        }
        mappings.put(start.candidateId(), new FieldMapping(prefix + "startDate", confidence, confirmed, null));
        mappings.put(pair.getLast().candidateId(), new FieldMapping(prefix + "endDate", confidence, confirmed, null));
        inferred.add(start.candidateId());
        inferred.add(pair.getLast().candidateId());
    }

    /** 칸 자신의 입력 형식이나 라벨이 날짜를 가리킬 때만 날짜 쌍으로 본다. */
    private static boolean hasDateEvidence(FieldCandidate field) {
        SemanticContext context = field.semanticContext();
        if (context != null && context.inputType() == InputType.DATE) {
            return true;
        }
        List<String> texts = new ArrayList<>();
        texts.add(field.displayName());
        texts.add(field.placeholder());
        if (context != null && context.labels() != null) {
            context.labels().stream()
                .filter(label -> label.source() != SemanticSource.SECTION_HEADING)
                .forEach(label -> texts.add(label.text()));
        }
        return texts.stream().anyMatch(text -> text != null && DATE_EVIDENCE.matcher(text).find());
    }
}
