package com.careerform.formanalysis.policy.infrastructure.mongo;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.FieldCandidate;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.FormControl;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.FormElement;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.Section;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.Site;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.Visibility;
import com.careerform.formanalysis.adapter.field.api.dto.response.FieldsAnalysisResponse;
import com.careerform.formanalysis.adapter.field.api.dto.response.FieldsAnalysisResponse.MappingStatus;
import com.careerform.formanalysis.adapter.field.api.dto.response.FieldsAnalysisResponse.MatchedFieldAnalysis;
import com.careerform.formanalysis.adapter.field.application.mapper.FieldsAnalysisMapper;
import com.careerform.formanalysis.adapter.field.application.service.FieldsAnalysisService;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest;
import com.careerform.formanalysis.adapter.preparation.api.dto.response.PreparationAnalysisResponse;
import com.careerform.formanalysis.adapter.preparation.application.service.PreparationAnalysisService;
import com.careerform.formanalysis.common.domain.FieldInteractionPolicy;
import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.common.domain.binding.DerivedBinding;
import com.careerform.formanalysis.common.domain.binding.DerivedRecipe;
import com.careerform.formanalysis.common.domain.binding.DirectBinding;
import com.careerform.formanalysis.common.domain.binding.LookupBinding;
import com.careerform.formanalysis.common.domain.binding.ValueBinding;
import com.careerform.formanalysis.common.domain.decision.WriteCommand;
import com.careerform.formanalysis.policy.application.routing.FormAnalysisRouter;
import com.careerform.formanalysis.policy.application.routing.RouteKind;
import com.careerform.formanalysis.policy.application.routing.TestRouters;

/** 삼성 채용 지원서 학력사항(섹션 {@code samsung-education})의 코드 안 정책. */
class SamsungEducationPolicyTest {
    private static final String HOST = "www.samsungcareers.com";
    private static final String PATH = "/resume/modify";
    private static final String SECTION = "samsung-education";

    private final FormAnalysisRouter router = TestRouters.samsungRouter(
        new InCodeSamsungPolicyProvider(new ProfileFields()));

    private static Map<String, ValueBinding> bindings() {
        LinkedHashMap<String, ValueBinding> bindings = new LinkedHashMap<String, ValueBinding>();
        bindings.put("finalEducation", new LookupBinding("education.university.latestEducationType",
            Map.of("고등학교", "고등학교", "전문대학(전문학사)", "전문학사", "대학(학사)", "학사",
                "대학원(석사)", "석사", "대학원(박사)", "박사")));
        bindings.put("highSchool", new DirectBinding("education.highSchool.schoolName"));
        bindings.put("highSchoolGraduation", new LookupBinding("education.highSchool.completionStatus",
            Map.of("졸업", "졸업", "졸업예정", "졸업 예정", "수료", "수료", "중퇴", "중퇴",
                "대입 검정고시", "검정고시")));
        bindings.put("highSchoolStart", new DerivedBinding(DerivedRecipe.YEAR_MONTH, "education.highSchool.startDate"));
        bindings.put("highSchoolEnd", new DerivedBinding(DerivedRecipe.YEAR_MONTH, "education.highSchool.endDate"));
        bindings.put("detailMajor", new DirectBinding("education.graduateSchool.researchField"));
        bindings.put("thesisTitle", new DirectBinding("education.graduateSchool.thesisTitle"));
        return bindings;
    }

    @Test
    void educationFieldsMapToTheirProfileKeys() {
        List<FieldCandidate> fields = bindings().keySet().stream().map(SamsungEducationPolicyTest::candidate).toList();

        FieldsAnalysisResponse response = analyze(request(List.of(section(SECTION, fields))));

        assertThat(response.mode()).isEqualTo(FieldsAnalysisResponse.Mode.ADAPTER);
        Map<String, MatchedFieldAnalysis> mapped = response.fields().stream()
            .filter(MatchedFieldAnalysis.class::isInstance).map(MatchedFieldAnalysis.class::cast)
            .collect(Collectors.toMap(MatchedFieldAnalysis::candidateId, field -> field));
        assertThat(mapped.keySet()).containsExactlyInAnyOrderElementsOf(bindings().keySet());
        bindings().forEach((key, binding) -> {
            MatchedFieldAnalysis field = mapped.get(key);
            assertThat(field.valueBinding()).as(key).isEqualTo(binding);
            assertThat(field.mappingStatus()).as(key).isEqualTo(MappingStatus.ADAPTER_VERIFIED);
            assertThat(field.writePlan().command()).as(key).isEqualTo(WriteCommand.SET_TEXT);
        });
    }

    @Test
    void theEducationSectionAloneStaysWithTheAdapter() {
        Section section = section(SECTION, List.of(candidate("highSchool")));

        assertThat(router.route(request(List.of(section))).kind()).isEqualTo(RouteKind.ADAPTER);
    }

    @Test
    void theEducationPreparationNeedsNoAction() {
        PreparationAnalysisRequest request = new PreparationAnalysisRequest(2, "prep",
            new PreparationAnalysisRequest.Site(HOST, PATH),
            List.of(new PreparationAnalysisRequest.Section(SECTION, null, null, List.of(), null)));

        PreparationAnalysisResponse response = new PreparationAnalysisService(router).analyze(request);

        assertThat(response.mode()).isEqualTo(PreparationAnalysisResponse.Mode.ADAPTER);
        assertThat(response.preparationPlans()).isEmpty();
    }

    @Test
    void basicAndEducationSectionsTogetherUseTheGenericRoute() {
        List<Section> sections = List.of(section("samsung-basic", List.of()),
            section(SECTION, List.of(candidate("highSchool"))));

        assertThat(router.route(request(sections)).kind()).isEqualTo(RouteKind.GENERIC);
    }

    private FieldsAnalysisResponse analyze(FieldsAnalysisRequest request) {
        return new FieldsAnalysisService(router,
            new FieldsAnalysisMapper(new FieldInteractionPolicy(), new ProfileFields()), new ProfileFields(),
            (siteHost, sitePath) -> null).analyze(request);
    }

    private static FieldsAnalysisRequest request(List<Section> sections) {
        return new FieldsAnalysisRequest(2, "fields", new Site(HOST, PATH), sections);
    }

    private static Section section(String id, List<FieldCandidate> fields) {
        return new Section(id, null, null, fields, null);
    }

    private static FieldCandidate candidate(String key) {
        String name = "samsung.education." + key;
        return new FieldCandidate(key, FormElement.INPUT, FormControl.TEXT, Visibility.VISIBLE, null, name, name,
            null, null, null, null, null);
    }
}
