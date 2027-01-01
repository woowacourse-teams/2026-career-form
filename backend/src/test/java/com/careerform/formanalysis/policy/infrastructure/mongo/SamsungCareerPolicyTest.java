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
import com.careerform.formanalysis.common.domain.binding.DirectBinding;
import com.careerform.formanalysis.common.domain.binding.LookupBinding;
import com.careerform.formanalysis.common.domain.binding.ValueBinding;
import com.careerform.formanalysis.common.domain.decision.WriteCommand;
import com.careerform.formanalysis.policy.application.routing.FormAnalysisRouter;
import com.careerform.formanalysis.policy.application.routing.RouteKind;
import com.careerform.formanalysis.policy.application.routing.TestRouters;

/** 삼성 채용 지원서 경력사항(섹션 {@code samsung-career})의 병역 코드 안 정책. */
class SamsungCareerPolicyTest {
    private static final String HOST = "www.samsungcareers.com";
    private static final String PATH = "/resume/modify";
    private static final String SECTION = "samsung-career";
    private static final String MILITARY = "military.military.";

    private final FormAnalysisRouter router = TestRouters.samsungRouter(
        new InCodeSamsungPolicyProvider(new ProfileFields()));

    private static Map<String, ValueBinding> bindings() {
        String served = "복무완료(병역필)/복무중(완료예정)";
        LinkedHashMap<String, ValueBinding> bindings = new LinkedHashMap<String, ValueBinding>();
        bindings.put("militaryStatus", new LookupBinding(MILITARY + "militaryStatus",
            Map.of("군필", served, "복무중", served, "미필", "미필", "비대상", "비대상", "면제", "면제")));
        bindings.put("dischargeType", new LookupBinding(MILITARY + "dischargeType", Map.ofEntries(
            Map.entry("만기제대", "만기제대"), Map.entry("명예제대", "명예제대"), Map.entry("불명예제대", "불명예제대"),
            Map.entry("상이제대", "상이제대"), Map.entry("의가사제대", "의가사제대"), Map.entry("의병제대", "의병제대"),
            Map.entry("부선망제대", "부선망제대"), Map.entry("소집해제", "소집해제"), Map.entry("예편", "예편"),
            Map.entry("공익근무소집해제", "공익근무소집해제"), Map.entry("방위소집해제", "방위소집해제"),
            Map.entry("복무중", "군복무중"))));
        bindings.put("militaryBranch", new LookupBinding(MILITARY + "militaryBranch", Map.of(
            "육군", "육군", "해군", "해군", "공군", "공군", "해병대", "해병", "전투경찰", "전경",
            "의무경찰", "의경", "의무소방", "의무소방")));
        bindings.put("militaryRank", new LookupBinding(MILITARY + "militaryRank",
            Map.of("이병", "이병", "일병", "일병", "상병", "상병", "병장", "병장")));
        bindings.put("serviceStart", new DirectBinding(MILITARY + "serviceStartDate"));
        bindings.put("serviceEnd", new DirectBinding(MILITARY + "serviceEndDate"));
        bindings.put("exemptionReason", new DirectBinding(MILITARY + "exemptionReason"));
        return bindings;
    }

    @Test
    void careerFieldsMapToTheirProfileKeys() {
        List<FieldCandidate> fields = bindings().keySet().stream().map(SamsungCareerPolicyTest::candidate).toList();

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
    void theCareerSectionAloneStaysWithTheAdapter() {
        Section section = section(SECTION, List.of(candidate("militaryStatus")));

        assertThat(router.route(request(List.of(section))).kind()).isEqualTo(RouteKind.ADAPTER);
    }

    @Test
    void theCareerPreparationNeedsNoAction() {
        PreparationAnalysisRequest request = new PreparationAnalysisRequest(2, "prep",
            new PreparationAnalysisRequest.Site(HOST, PATH),
            List.of(new PreparationAnalysisRequest.Section(SECTION, null, null, List.of(), null)));

        PreparationAnalysisResponse response = new PreparationAnalysisService(router).analyze(request);

        assertThat(response.mode()).isEqualTo(PreparationAnalysisResponse.Mode.ADAPTER);
        assertThat(response.preparationPlans()).isEmpty();
    }

    @Test
    void careerWithAnotherSamsungSectionUsesTheGenericRoute() {
        List<Section> sections = List.of(section("samsung-education", List.of()),
            section(SECTION, List.of(candidate("militaryStatus"))));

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
        String name = "samsung.career." + key;
        return new FieldCandidate(key, FormElement.INPUT, FormControl.TEXT, Visibility.VISIBLE, null, name, name,
            null, null, null, null, null);
    }
}
