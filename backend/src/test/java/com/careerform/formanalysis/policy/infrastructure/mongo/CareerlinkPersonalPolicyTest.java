package com.careerform.formanalysis.policy.infrastructure.mongo;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.FieldCandidate;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.FormControl;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.FormElement;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.Option;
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
import com.careerform.formanalysis.policy.application.routing.GenericRouteKind;
import com.careerform.formanalysis.policy.application.routing.RouteKind;
import com.careerform.formanalysis.policy.application.routing.TestRouters;

/** 커리어링크 지원서 기본정보(섹션 {@code careerlink-personal})의 코드 안 정책과 범용 대체. */
class CareerlinkPersonalPolicyTest {
    private static final String HOST = "sample.careerlink.kr";
    private static final String PATH = "/jobs/apply";
    private static final String SECTION = "careerlink-personal";
    private static final FormControl TEXT = FormControl.TEXT;
    private static final FormControl RADIO = FormControl.RADIO;

    private final FormAnalysisRouter router = TestRouters.careerlinkRouter(
        new InCodeCareerlinkPolicyProvider(new ProfileFields()));

    private static Map<String, ValueBinding> bindings() {
        LinkedHashMap<String, ValueBinding> bindings = new LinkedHashMap<String, ValueBinding>();
        bindings.put("englishName", new DerivedBinding(DerivedRecipe.ENGLISH_FULL_NAME_FAMILY_FIRST));
        bindings.put("hanjaName", new DerivedBinding(DerivedRecipe.HANJA_FULL_NAME));
        bindings.put("birthDate", new DirectBinding("personal.personal.birthDate"));
        bindings.put("postalCode", new DirectBinding("contact.contact.postalCode"));
        bindings.put("address", new DirectBinding("contact.contact.addressLine1"));
        bindings.put("addressDetail", new DirectBinding("contact.contact.addressLine2"));
        bindings.put("gender", new LookupBinding("personal.personal.gender", Map.of("남성", "남", "여성", "여")));
        bindings.put("militaryStatus", new LookupBinding("military.military.militaryStatus",
            Map.of("군필", "군필", "미필", "미필", "면제", "면제", "비대상", "해당없음")));
        bindings.put("militaryBranch", new LookupBinding("military.military.militaryBranch",
            Map.of("육군", "육군", "해군", "해군", "공군", "공군", "해병대", "해병", "전투경찰", "전경", "의무경찰", "의경",
                "해양경찰", "해경", "의무소방", "의무소방")));
        bindings.put("militaryRank", new LookupBinding("military.military.militaryRank",
            Map.of("이병", "이병", "일병", "일병", "상병", "상병", "병장", "병장")));
        bindings.put("militarySpecialty", new DirectBinding("military.military.militarySpecialty"));
        bindings.put("serviceStartDate", new DirectBinding("military.military.serviceStartDate"));
        bindings.put("serviceEndDate", new DirectBinding("military.military.serviceEndDate"));
        bindings.put("dischargeType", new LookupBinding("military.military.dischargeType",
            Map.of("만기전역", "만기제대", "만기제대", "만기제대", "의가사전역", "의가사제대", "의가사제대", "의가사제대",
                "의병전역", "의병제대", "의병제대", "의병제대", "불명예전역", "불명예제대", "불명예제대", "불명예제대",
                "소집해제", "소집해제", "기타", "기타")));
        bindings.put("exemptionReason", new DirectBinding("military.military.exemptionReason"));
        bindings.put("nationality", new DirectBinding("personal.personal.nationality"));
        bindings.put("emergencyCountryCode", new LookupBinding("contact.contact.residenceCountry",
            Map.of("대한민국", "+82", "한국", "+82")));
        bindings.put("emergencyPhone", new DirectBinding("contact.contact.emergencyPhoneNumber"));
        bindings.put("desiredSalary", new DirectBinding("compensation.compensation.desiredSalary"));
        bindings.put("previousSalary", new DirectBinding("compensation.compensation.previousSalary"));
        bindings.put("disability", new LookupBinding("disability.disability.disabilityStatus",
            Map.of("대상", "대상", "비대상", "비대상")));
        bindings.put("disabilityGrade", new LookupBinding("disability.disability.disabilityGrade",
            Map.of("중증", "중증", "경증", "경증")));
        bindings.put("disabilityType", new DirectBinding("disability.disability.disabilityType"));
        bindings.put("disabilityNumber", new DirectBinding("disability.disability.disabilityRegistrationNumber"));
        bindings.put("veteran", new LookupBinding("veteran.veteran.veteranStatus",
            Map.of("대상", "대상", "비대상", "비대상")));
        bindings.put("veteranRelation", new DirectBinding("veteran.veteran.veteranRelation"));
        bindings.put("veteranNumber", new DirectBinding("veteran.veteran.veteranNumber"));
        return bindings;
    }

    @Test
    void personalFieldsMapToTheirProfileKeys() {
        List<FieldCandidate> fields = bindings().keySet().stream().map(key -> candidate(key, control(key))).toList();

        FieldsAnalysisResponse response = analyze(request(HOST, PATH, section(SECTION, fields)));

        assertThat(response.mode()).isEqualTo(FieldsAnalysisResponse.Mode.ADAPTER);
        Map<String, MatchedFieldAnalysis> mapped = response.fields().stream()
            .filter(MatchedFieldAnalysis.class::isInstance).map(MatchedFieldAnalysis.class::cast)
            .collect(Collectors.toMap(MatchedFieldAnalysis::candidateId, field -> field));
        assertThat(mapped.keySet()).containsExactlyInAnyOrderElementsOf(bindings().keySet());
        bindings().forEach((key, binding) -> {
            MatchedFieldAnalysis field = mapped.get(key);
            assertThat(field.valueBinding()).as(key).isEqualTo(binding);
            assertThat(field.mappingStatus()).as(key).isEqualTo(MappingStatus.ADAPTER_VERIFIED);
            assertThat(field.writePlan().command()).as(key)
                .isEqualTo(control(key) == RADIO ? WriteCommand.CHECK_RADIO : WriteCommand.SET_TEXT);
        });
    }

    @Test
    void aPageWithoutWritablePersonalFieldsStaysWithTheAdapter() {
        FieldsAnalysisResponse response = analyze(request(HOST, PATH, section(SECTION, List.of())));

        assertThat(response.mode()).isEqualTo(FieldsAnalysisResponse.Mode.ADAPTER);
        assertThat(response.fields()).isEmpty();
    }

    @Test
    void preparationNeedsNoAction() {
        PreparationAnalysisResponse response = new PreparationAnalysisService(router).analyze(preparation(SECTION));

        assertThat(response.mode()).isEqualTo(PreparationAnalysisResponse.Mode.ADAPTER);
        assertThat(response.preparationPlans()).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({
        "careerlink.kr, /jobs/apply",
        "samplecareerlink.kr, /jobs/apply",
        ".careerlink.kr, /jobs/apply",
        "sample.careerlink.kr.example.com, /jobs/apply",
        "sample.careerlink.kr, /jobs",
        "sample.careerlink.kr, /jobs/apply/*"
    })
    void lookAlikeHostsAndOtherPathsKeepTheGenericRoute(String host, String path) {
        Section section = section(SECTION, List.of(candidate("englishName", TEXT)));

        assertThat(router.route(request(host, path, section)).kind()).isEqualTo(RouteKind.GENERIC);
    }

    @Test
    void theHostIsMatchedCaseInsensitivelyWithoutItsTrailingDot() {
        Section section = section(SECTION, List.of(candidate("englishName", TEXT)));

        assertThat(router.route(request("Sample.CareerLink.kr.", PATH, section)).kind()).isEqualTo(RouteKind.ADAPTER);
    }

    @ParameterizedTest
    @ValueSource(strings = {"generic-section", "two-sections"})
    void aRequestThatIsNotTheCareerlinkSectionUsesTheGenericRoute(String change) {
        FieldCandidate name = candidate("englishName", TEXT);
        List<Section> sections = switch (change) {
            case "generic-section" -> List.of(section("section-1", List.of(name)));
            default -> List.of(section(SECTION, List.of(name)), section("section-2", List.of()));
        };

        assertThat(router.route(new FieldsAnalysisRequest(2, "fields", new Site(HOST, PATH), sections)).kind())
            .isEqualTo(RouteKind.GENERIC);
    }

    @Test
    void aPreparationThatIsNotTheCareerlinkSectionUsesTheGenericRoute() {
        assertThat(router.route(preparation("section-1")).kind()).isEqualTo(RouteKind.GENERIC);
    }

    @Test
    void genericOnlyRequestsStayAllowed() {
        assertThat(router.routeGeneric(HOST, PATH)).isEqualTo(GenericRouteKind.GENERIC);
    }

    private FieldsAnalysisResponse analyze(FieldsAnalysisRequest request) {
        return new FieldsAnalysisService(router,
            new FieldsAnalysisMapper(new FieldInteractionPolicy(), new ProfileFields()), new ProfileFields(),
            (siteHost, sitePath) -> null).analyze(request);
    }

    private static FormControl control(String key) {
        return Set.of("gender", "militaryStatus", "disability", "veteran").contains(key) ? RADIO : TEXT;
    }

    private static FieldsAnalysisRequest request(String host, String path, Section section) {
        return new FieldsAnalysisRequest(2, "fields", new Site(host, path), List.of(section));
    }

    private static Section section(String id, List<FieldCandidate> fields) {
        return new Section(id, null, null, fields, null);
    }

    private static PreparationAnalysisRequest preparation(String sectionId) {
        return new PreparationAnalysisRequest(2, "prep", new PreparationAnalysisRequest.Site(HOST, PATH),
            List.of(new PreparationAnalysisRequest.Section(sectionId, null, null, List.of(), null)));
    }

    private static FieldCandidate candidate(String key, FormControl control) {
        List<Option> options = control == TEXT ? null : List.of(new Option("01", "남"), new Option("02", "여"));
        String name = "careerlink.personal." + key;
        return new FieldCandidate(key, FormElement.INPUT, control, Visibility.VISIBLE, null, name, name,
            null, null, null, null, options);
    }
}
