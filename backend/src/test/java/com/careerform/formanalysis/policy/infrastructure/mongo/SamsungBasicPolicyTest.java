package com.careerform.formanalysis.policy.infrastructure.mongo;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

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
import com.careerform.formanalysis.policy.application.routing.GenericRouteKind;
import com.careerform.formanalysis.policy.application.routing.RouteKind;
import com.careerform.formanalysis.policy.application.routing.TestRouters;

/** 삼성 채용 지원서 기본정보(섹션 {@code samsung-basic})의 코드 안 정책과 범용 대체. */
class SamsungBasicPolicyTest {
    private static final String HOST = "www.samsungcareers.com";
    private static final String PATH = "/resume/modify";
    private static final String SECTION = "samsung-basic";

    private final FormAnalysisRouter router = TestRouters.samsungRouter(
        new InCodeSamsungPolicyProvider(new ProfileFields()));

    private static Map<String, ValueBinding> bindings() {
        LinkedHashMap<String, ValueBinding> bindings = new LinkedHashMap<String, ValueBinding>();
        bindings.put("familyName", new DirectBinding("personal.personal.koreanFamilyName"));
        bindings.put("givenName", new DirectBinding("personal.personal.koreanGivenName"));
        bindings.put("englishFamilyName", new DirectBinding("personal.personal.englishFamilyName"));
        bindings.put("englishGivenName", new DirectBinding("personal.personal.englishGivenName"));
        bindings.put("occupation", new DerivedBinding(DerivedRecipe.CURRENT_OCCUPATION_STATUS, null, "기업체인력", "학생"));
        bindings.put("disability", new LookupBinding("disability.disability.disabilityType", Map.ofEntries(
            Map.entry("해당없음", "해당없음"), Map.entry("지체장애", "지체장애"), Map.entry("뇌병변장애", "뇌병변장애"),
            Map.entry("시각장애", "시각장애"), Map.entry("청각장애", "청각장애"), Map.entry("언어장애", "언어장애"),
            Map.entry("지적장애", "지적장애"), Map.entry("정신장애", "정신장애"), Map.entry("자폐성장애", "자폐성장애"),
            Map.entry("신장장애", "신장장애"), Map.entry("심장장애", "심장장애"), Map.entry("호흡기장애", "호흡기장애"),
            Map.entry("간장애", "간장애"), Map.entry("안면장애", "안면장애"), Map.entry("장루/요루장애", "장루/요루장애"),
            Map.entry("뇌전증장애", "뇌전증장애"), Map.entry("췌장장애", "췌장장애"),
            Map.entry("상이 국가유공자", "상이 국가유공자"), Map.entry("중증환자(지병)", "중증환자(지병)"),
            Map.entry("기타장애", "기타장애"), Map.entry("뇌전증장애(간질장애)", "뇌전증장애"),
            Map.entry("지적장애(정신박약/정신지체)", "지적장애"), Map.entry("자폐성장애(발달장애)", "자폐성장애"),
            Map.entry("안면변형장애", "안면장애"), Map.entry("장루・요루장애", "장루/요루장애"),
            Map.entry("장루·요루장애", "장루/요루장애"),
            Map.entry("장루요루장애", "장루/요루장애"), Map.entry("기타", "기타장애"), Map.entry("비대상", "해당없음"))));
        bindings.put("disabilityGrade", new LookupBinding("disability.disability.disabilityGrade",
            Map.of("중증", "심한 장애", "경증", "심하지 않은 장애")));
        bindings.put("veteran", new LookupBinding("veteran.veteran.veteranType", Map.ofEntries(
            Map.entry("순국선열", "순국선열"), Map.entry("애국지사", "애국지사"), Map.entry("전몰군경", "전몰군경"),
            Map.entry("전상군경", "전상군경"), Map.entry("순직군경", "순직군경"), Map.entry("공상군경", "공상군경"),
            Map.entry("무공수훈자", "무공수훈자"), Map.entry("보훈수훈자", "보훈수훈자"),
            Map.entry("6.25참전 재일학도의용군인", "6.25참전 재일학도의용군인"),
            Map.entry("4.19혁명 사망자", "4.19혁명 사망자"), Map.entry("4.19혁명 부상자", "4.19혁명 부상자"),
            Map.entry("4.19혁명 공로자", "4.19혁명 공로자"), Map.entry("순직공무원", "순직공무원"),
            Map.entry("공상공무원", "공상공무원"),
            Map.entry("국가사회발전 특별공로 순직자.상이자", "국가사회발전 특별공로 순직자.상이자"),
            Map.entry("광주민주유공자", "광주민주유공자"),
            Map.entry("광주민주화운동 사망자 또는 행방불명자", "광주민주화운동 사망자 또는 행방불명자"),
            Map.entry("광주민주화운동 부상자", "광주민주화운동 부상자"),
            Map.entry("기타 광주민주화운동희생자", "기타 광주민주화운동희생자"), Map.entry("참전유공자", "참전유공자"),
            Map.entry("월남전참전", "월남전참전"), Map.entry("국내전방근무", "국내전방근무"),
            Map.entry("고엽제후유증2세환자", "고엽제후유증2세환자"), Map.entry("유족", "유족"),
            Map.entry("제대군인", "제대군인"), Map.entry("특별공로상이자및특별공로자", "특별공로상이자및특별공로자"),
            Map.entry("특별공로순직자", "특별공로순직자"), Map.entry("재해부상군경", "재해부상군경"),
            Map.entry("특수임무유공자", "특수임무유공자"), Map.entry("비대상", "해당없음"))));
        bindings.put("veteranNumber", new DirectBinding("veteran.veteran.veteranNumber"));
        bindings.put("postalCode", new DirectBinding("contact.contact.postalCode"));
        bindings.put("address", new DirectBinding("contact.contact.addressLine1"));
        bindings.put("addressDetail", new DirectBinding("contact.contact.addressLine2"));
        bindings.put("phoneCountry", new DirectBinding("contact.contact.phoneNumber"));
        bindings.put("phone", new DirectBinding("contact.contact.phoneNumber"));
        return bindings;
    }

    @Test
    void basicFieldsMapToTheirProfileKeys() {
        List<FieldCandidate> fields = bindings().keySet().stream().map(SamsungBasicPolicyTest::candidate).toList();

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
            assertThat(field.writePlan().command()).as(key).isEqualTo(WriteCommand.SET_TEXT);
        });
    }

    @Test
    void aPageWithoutWritableBasicFieldsStaysWithTheAdapter() {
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
        "samsungcareers.com, /resume/modify",
        "m.samsungcareers.com, /resume/modify",
        "wwwsamsungcareers.com, /resume/modify",
        "www.samsungcareers.com.example.com, /resume/modify",
        "www.samsungcareers.com.., /resume/modify",
        "www.samsungcareers.co.kr, /resume/modify",
        "www.samsungcareers.com, /resume",
        "www.samsungcareers.com, /resume/modify/*",
        "www.samsungcareers.com, /resume/view"
    })
    void lookAlikeHostsAndOtherPathsKeepTheGenericRoute(String host, String path) {
        Section section = section(SECTION, List.of(candidate("familyName")));

        assertThat(router.route(request(host, path, section)).kind()).isEqualTo(RouteKind.GENERIC);
    }

    @ParameterizedTest
    @ValueSource(strings = {"WWW.SamsungCareers.com", "www.samsungcareers.com."})
    void theHostIsMatchedCaseInsensitivelyWithOneTrailingDot(String host) {
        Section section = section(SECTION, List.of(candidate("familyName")));

        assertThat(router.route(request(host, PATH, section)).kind()).isEqualTo(RouteKind.ADAPTER);
    }

    @ParameterizedTest
    @ValueSource(strings = {"generic-section", "two-sections"})
    void aRequestThatIsNotTheSamsungSectionUsesTheGenericRoute(String change) {
        FieldCandidate name = candidate("familyName");
        List<Section> sections = switch (change) {
            case "generic-section" -> List.of(section("section-1", List.of(name)));
            default -> List.of(section(SECTION, List.of(name)), section("section-2", List.of()));
        };

        assertThat(router.route(new FieldsAnalysisRequest(2, "fields", new Site(HOST, PATH), sections)).kind())
            .isEqualTo(RouteKind.GENERIC);
    }

    @Test
    void aPreparationThatIsNotTheSamsungSectionUsesTheGenericRoute() {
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

    private static FieldCandidate candidate(String key) {
        String name = "samsung.basic." + key;
        return new FieldCandidate(key, FormElement.INPUT, FormControl.TEXT, Visibility.VISIBLE, null, name, name,
            null, null, null, null, null);
    }
}
