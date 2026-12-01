package com.careerform.formanalysis.application.correction;

import java.util.List;
import java.util.Map;
import java.util.Set;

import com.careerform.formanalysis.domain.GenericProfileSemantics;
import com.careerform.formanalysis.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.api.dto.request.GenericFieldsRequest.FieldCandidate;
import com.careerform.formanalysis.api.dto.request.GenericFieldsRequest.FormElement;
import com.careerform.formanalysis.infrastructure.llm.ChoiceFieldResolver.Mapping;
import com.careerform.formanalysis.api.dto.response.GenericFieldsResponse.NameBinding;

/** 모델 답을 쓰면 안 되는 칸을 기권으로 되돌린다. */
public final class GenericAbstainRules {

    private static final Set<String> NAME_KEYS = Set.of("personal.personal.koreanFamilyName",
        "personal.personal.koreanGivenName", "personal.personal.englishFamilyName",
        "personal.personal.englishGivenName");

    private GenericAbstainRules() {
    }

    public static void dropStatusOnNonYesNoChoices(List<FieldCandidate> candidates, Map<String, Mapping> mappings) {
        // 예/아니오 상태 키는 긍정·부정 두 의미만 가진 선택칸에만 둔다. 종류를 고르는 칸에 붙은 상태 키는 기권한다.
        for (FieldCandidate candidate : candidates) {
            Mapping current = mappings.get(candidate.candidateId());
            if (current != null && current.binding() == null
                && GenericProfileSemantics.isYesNoStatusKey(current.profileFieldKey())
                && !(current.profileFieldKey().endsWith(".transferStatus")
                    && GenericProfileSemantics.isAdmissionKindChoice(candidate))
                && GenericProfileSemantics.meaningfulChoiceOptions(candidate) != null
                && !GenericProfileSemantics.isPositiveNegativeChoice(candidate)) {
                mappings.put(candidate.candidateId(),
                    new Mapping(null, current.confidence(), current.categoryConfirmed(), null));
            }
        }
    }

    public static void keepNamesOutOfTextAreas(GenericFieldsRequest request, Map<String, Mapping> mappings) {
        // 이름은 한 줄 입력칸에만 쓴다. 자기소개서 같은 여러 줄 칸에 이름을 넣지 않는다.
        for (FieldCandidate candidate : request.fieldCandidatesInTraversalOrder()) {
            Mapping mapping = mappings.get(candidate.candidateId());
            if (mapping != null && candidate.element() == FormElement.TEXTAREA
                && (mapping.binding() instanceof NameBinding || mapping.profileFieldKey() != null
                    && NAME_KEYS.contains(mapping.profileFieldKey()))) {
                mappings.put(candidate.candidateId(),
                    new Mapping(null, mapping.confidence(), mapping.categoryConfirmed(), null));
            }
        }
    }
}
