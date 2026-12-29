package com.careerform.formanalysis.generic.field.domain.rule;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.FieldCandidate;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.FormElement;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Visibility;
import com.careerform.formanalysis.generic.field.domain.FieldMapping;
import com.careerform.formanalysis.generic.field.domain.decision.Inference;

/** 어학 점수 칸과 등급 칸을 결과 후보로 함께 표시한다. */
public final class LanguageResultRule {

    private static final String LANGUAGE_RESULT = "languages.languageTest.grade";
    private static final Pattern SCORE_LABEL =
        Pattern.compile("(?:시험|취득)?점수|score", Pattern.CASE_INSENSITIVE);
    private static final Pattern GRADE_LABEL =
        Pattern.compile("등급|급수|레벨|grade|level", Pattern.CASE_INSENSITIVE);

    private LanguageResultRule() {
    }

    /**
     * 한 어학 기록 안에 기권한 점수 입력칸과 등급 선택칸이 하나씩 있으면 둘 다 후보로 표시한다.
     * 어느 칸이 맞는지는 값 모양에 달려 있어 서버는 고르지 않는다(LANGUAGE_RESULT_CRITERION).
     */
    public static void mark(
        List<FieldCandidate> fields,
        Map<String, FieldMapping> mappings,
        Map<String, Inference> targets
    ) {
        boolean languageRecord = false;
        List<String> resultMapped = new ArrayList<>();
        for (FieldCandidate field : fields) {
            FieldMapping mapping = mappings.get(field.candidateId());
            String key = mapping == null ? null : mapping.profileFieldKey();
            if (LANGUAGE_RESULT.equals(key)) {
                resultMapped.add(field.candidateId());
            }
            languageRecord |= key != null && key.startsWith("languages.languageTest.");
        }
        if (!languageRecord) {
            return;
        }
        List<FieldCandidate> scores = resultCandidates(fields, mappings, FormElement.INPUT,
            SCORE_LABEL);
        List<FieldCandidate> grades = resultCandidates(fields, mappings, FormElement.SELECT,
            GRADE_LABEL);
        if (scores.size() != 1 || grades.size() != 1) {
            return;
        }
        FieldCandidate score = scores.getFirst();
        FieldCandidate grade = grades.getFirst();
        // 모델이 한 칸만 골랐으면 그 판정을 따른다. 둘 다 기권했거나 둘 다 같은 키를 받은 경우만 후보로 남긴다.
        boolean bothAbstained = resultMapped.isEmpty();
        boolean bothDuplicated = resultMapped.size() == 2 && resultMapped.contains(score.candidateId())
            && resultMapped.contains(grade.candidateId());
        if (!bothAbstained && !bothDuplicated) {
            return;
        }
        for (FieldCandidate field : List.of(score, grade)) {
            FieldMapping current = mappings.get(field.candidateId());
            mappings.put(field.candidateId(), new FieldMapping(LANGUAGE_RESULT,
                current == null || current.profileFieldKey() == null ? 0.9 : current.confidence(),
                current == null || current.categoryConfirmed(), null));
        }
        targets.put(score.candidateId(), Inference.LANGUAGE_SCORE);
        targets.put(grade.candidateId(), Inference.LANGUAGE_GRADE);
    }

    private static List<FieldCandidate> resultCandidates(
        List<FieldCandidate> fields,
        Map<String, FieldMapping> mappings,
        FormElement element,
        Pattern label
    ) {
        return fields.stream().filter(field -> {
            FieldMapping mapping = mappings.get(field.candidateId());
            String name = field.displayName() == null ? "" : Normalizer.normalize(field.displayName(),
                Normalizer.Form.NFKC).replaceAll("[\\s()\\[\\]*:]+", "");
            boolean open = mapping == null || mapping.binding() == null && mapping.reason() == null
                && (mapping.profileFieldKey() == null || LANGUAGE_RESULT.equals(mapping.profileFieldKey()));
            return field.visibility() == Visibility.VISIBLE && field.element() == element
                && open && label.matcher(name).matches();
        }).toList();
    }
}
