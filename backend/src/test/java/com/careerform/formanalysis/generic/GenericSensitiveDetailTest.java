package com.careerform.formanalysis.generic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.careerform.formanalysis.generic.field.domain.FieldMapping;
import com.careerform.formanalysis.generic.field.domain.FieldMappingsFixtures;
import com.careerform.formanalysis.ai.analyzer.choice.ChoiceFieldAnalyzer;
import com.careerform.formanalysis.common.domain.FieldInteractionPolicy;
import com.careerform.formanalysis.generic.field.api.dto.response.GenericFieldsResponse;
import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.generic.field.application.service.GenericFieldsService;
import com.careerform.formanalysis.policy.application.routing.TestRouters;
import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.FieldCandidate;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.FormControl;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.FormElement;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Option;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.SemanticContext;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Visibility;
import com.careerform.formanalysis.common.domain.decision.WriteCommand;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest;

/** 보훈·장애 여부를 고르면 나타나는 상세 선택칸을 라벨로 판정한다. */
class GenericSensitiveDetailTest {

    private static final FieldMapping ABSTAIN = new FieldMapping(null, 0.0, true, null);

    @ParameterizedTest
    @CsvSource({"장애내용,disability.disability.disabilityType", "장애 유형,disability.disability.disabilityType",
        "장애정도,disability.disability.disabilityGrade", "장애 등급,disability.disability.disabilityGrade"})
    void mapsDisabilityDetailSelects(String label, String key) {
        var response = analyze(List.of(select("d", label)), Map.of("d", ABSTAIN));

        assertThat(field(response, "d").profileFieldKey()).isEqualTo(key);
    }

    @ParameterizedTest
    @CsvSource({"보훈구분,veteran.veteran.veteranType", "보훈 유형,veteran.veteran.veteranType"})
    void mapsVeteranTypeSelects(String label, String key) {
        var response = analyze(List.of(select("v", label)), Map.of("v", ABSTAIN));

        assertThat(field(response, "v").profileFieldKey()).isEqualTo(key);
    }

    @Test
    void mapsAVeteranNumberText() {
        var response = analyze(List.of(text("n", "보훈번호 입력")), Map.of("n", ABSTAIN));

        assertThat(field(response, "n").profileFieldKey()).isEqualTo("veteran.veteran.veteranNumber");
    }

    @Test
    void correctsADisabilityDetailTheModelGaveAnotherDisabilityKey() {
        var response = analyze(List.of(select("d", "장애정도")),
            Map.of("d", new FieldMapping("disability.disability.disabilityType", 0.8, true, null)));

        assertThat(field(response, "d").profileFieldKey()).isEqualTo("disability.disability.disabilityGrade");
    }

    @Test
    void mapsARelationSelectNextToVeteranFields() {
        var response = analyze(List.of(text("n", "보훈번호"), select("r", "관계")),
            Map.of("n", new FieldMapping("veteran.veteran.veteranNumber", 0.98, true, null), "r", ABSTAIN));

        assertThat(field(response, "r").profileFieldKey()).isEqualTo("veteran.veteran.veteranRelation");
    }

    @Test
    void leavesARelationSelectWithoutVeteranContext() {
        var response = analyze(List.of(text("n", "가족 이름"), select("r", "관계")),
            Map.of("n", ABSTAIN, "r", ABSTAIN));

        assertThat(field(response, "r").profileFieldKey()).isNull();
    }

    @Test
    void keepsANonSensitiveModelKey() {
        var response = analyze(List.of(select("d", "장애정도")),
            Map.of("d", new FieldMapping("personal.personal.gender", 0.9, true, null)));

        assertThat(field(response, "d").profileFieldKey()).isEqualTo("personal.personal.gender");
    }

    private static GenericFieldsResponse.Field field(GenericFieldsResponse response, String id) {
        return response.fields().stream().filter(field -> field.candidateId().equals(id)).findFirst().orElseThrow();
    }

    private static FieldCandidate text(String id, String label) {
        return new FieldCandidate(id, FormElement.INPUT, FormControl.TEXT, Visibility.VISIBLE, label, null, null,
            null, null, null, null, null, new SemanticContext(null, null, null, null, null, null, null, null), null);
    }

    private static FieldCandidate select(String id, String label) {
        return new FieldCandidate(id, FormElement.SELECT, FormControl.SELECT, Visibility.VISIBLE, label, null, null,
            null, null, null, null, List.of(new Option(id + "1", "A"), new Option(id + "2", "B")),
            new SemanticContext(null, null, null, null, null, null, null, null), null);
    }

    private static GenericFieldsResponse analyze(List<FieldCandidate> fields, Map<String, FieldMapping> mappings) {
        var request = new GenericFieldsRequest(2, "sensitive-detail",
            new GenericFieldsRequest.Site("example.test", "/apply"),
            List.of(GenericFieldsJevHttp.section("sensitive", "SENSITIVE", fields)),
            List.of(WriteCommand.SET_TEXT, WriteCommand.SELECT_OPTION));
        var resolver = mock(ChoiceFieldAnalyzer.class);
        when(resolver.resolve(request)).thenReturn(FieldMappingsFixtures.answered(mappings, 1));
        return GenericFieldsService.withoutPolicies(Optional.of(resolver),
            TestRouters.router((host, path) -> new CompanyFormPolicyProvider.NotRegistered()),
            new FieldInteractionPolicy(), new ProfileFields()).analyze(request);
    }
}
