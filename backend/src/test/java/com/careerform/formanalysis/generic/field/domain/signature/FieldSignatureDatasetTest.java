package com.careerform.formanalysis.generic.field.domain.signature;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.careerform.evaluation.domain.CallKind;
import com.careerform.evaluation.domain.CaseCall;
import com.careerform.evaluation.domain.EvaluationCase;
import com.careerform.evaluation.service.DatasetLoader;
import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.common.domain.SectionCategories;
import com.careerform.formanalysis.generic.GenericFieldsJevHttp;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest;

/**
 * 평가 데이터의 칸 매칭 요청으로 칸 서명이 답이 다른 칸을 하나로 묶지 않는지 본다.
 * 같은 서명에 정답이 둘이면 한쪽만 보고 통과시킨 정책이 다른 쪽에 틀린 답을 낸다.
 */
@DisplayName("평가 데이터 v6로 본 칸 서명")
class FieldSignatureDatasetTest {

    private static final String DATASET = "generic-matching";
    private static final int VERSION = 6;

    private final FieldSignatures signatures = new FieldSignatures(new SectionCategories(new ProfileFields()));

    @Test
    @DisplayName("한 사이트 안에서 같은 서명에 정답이 둘인 칸이 없다")
    void noSignatureHasTwoAnswersWithinSite() {
        Map<String, Map<String, Set<String>>> answersBySite = new TreeMap<>();
        Map<String, Integer> fieldsBySite = new TreeMap<>();
        for (EvaluationCase evaluationCase : cases()) {
            for (CaseCall call : fieldCalls(evaluationCase)) {
                Map<String, String> bySignature = signatures.of(request(call));
                Map<String, Set<String>> answers =
                    answersBySite.computeIfAbsent(evaluationCase.siteId(), site -> new LinkedHashMap<>());
                bySignature.forEach((candidateId, signature) -> answers
                    .computeIfAbsent(signature, key -> new HashSet<>())
                    .add(String.valueOf(call.expected().get(candidateId))));
                fieldsBySite.merge(evaluationCase.siteId(), bySignature.size(), Integer::sum);
            }
        }

        assertThat(fieldsBySite).isEqualTo(Map.of("nhn-careers", 52, "woowahan-recruitment", 111));
        answersBySite.forEach((site, answers) -> assertThat(answers.values())
            .as(site).allSatisfy(values -> assertThat(values).hasSize(1)));
    }

    @Test
    @DisplayName("같은 공고의 화면 셋에서 서명은 54개이고 칸 111개 가운데 89개가 다른 화면에도 같은 서명으로 나온다")
    void signaturesReappearAcrossScreensOfOneSite() {
        Map<String, Set<String>> screensBySignature = new LinkedHashMap<>();
        Map<String, Map<String, String>> signaturesByScreen = new LinkedHashMap<>();
        for (EvaluationCase evaluationCase : cases()) {
            if (!"woowahan-recruitment".equals(evaluationCase.siteId())) {
                continue;
            }
            for (CaseCall call : fieldCalls(evaluationCase)) {
                Map<String, String> bySignature = signatures.of(request(call));
                signaturesByScreen.put(evaluationCase.caseId(), bySignature);
                bySignature.values().forEach(signature -> screensBySignature
                    .computeIfAbsent(signature, key -> new HashSet<>()).add(evaluationCase.caseId()));
            }
        }
        long reappearing = signaturesByScreen.values().stream()
            .flatMap(bySignature -> bySignature.values().stream())
            .filter(signature -> screensBySignature.get(signature).size() > 1)
            .count();

        assertThat(signaturesByScreen).hasSize(3);
        assertThat(Map.of("signatures", screensBySignature.size(), "reappearing", (int) reappearing))
            .isEqualTo(Map.of("signatures", 54, "reappearing", 89));
    }

    private static List<EvaluationCase> cases() {
        return new DatasetLoader(DatasetLoader.classpath(FieldSignatureDatasetTest.class.getClassLoader()))
            .load(DATASET, VERSION).cases();
    }

    private static List<CaseCall> fieldCalls(EvaluationCase evaluationCase) {
        return evaluationCase.calls().stream().filter(call -> call.kind() == CallKind.GENERIC_FIELDS).toList();
    }

    private static GenericFieldsRequest request(CaseCall call) {
        return GenericFieldsJevHttp.JSON.treeToValue(call.request(), GenericFieldsRequest.class);
    }
}
