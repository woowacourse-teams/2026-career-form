package com.careerform.formanalysis.policy.infrastructure.mongo;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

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
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest.ActionCandidate;
import com.careerform.formanalysis.adapter.preparation.api.dto.response.PreparationAnalysisResponse;
import com.careerform.formanalysis.adapter.preparation.api.dto.response.PreparationAnalysisResponse.AddRepeatableGroupPlan;
import com.careerform.formanalysis.adapter.preparation.application.service.PreparationAnalysisService;
import com.careerform.formanalysis.common.domain.FieldInteractionPolicy;
import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.common.domain.binding.DerivedBinding;
import com.careerform.formanalysis.common.domain.binding.DerivedRecipe;
import com.careerform.formanalysis.common.domain.binding.DirectBinding;
import com.careerform.formanalysis.common.domain.binding.LookupBinding;
import com.careerform.formanalysis.common.domain.binding.ValueBinding;
import com.careerform.formanalysis.common.domain.decision.WriteCommand;
import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider.NotRegistered;
import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider.Unavailable;
import com.careerform.formanalysis.policy.application.routing.FormAnalysisRouter;
import com.careerform.formanalysis.policy.application.routing.GreetingDomainEvidence.Decision;
import com.careerform.formanalysis.policy.application.routing.RouteKind;
import com.careerform.formanalysis.policy.application.routing.TestRouters;

/** 롯데그룹 통합 채용 지원서 개인정보 패널(섹션 {@code lotte-personal})의 코드 안 정책. */
class LottePersonalPolicyTest {
    private static final String HOST = "recruit.lotte.co.kr";
    private static final String PATH = "/apply/write/*";
    private static final String SECTION = "lotte-personal";
    private static final FormControl TEXT = FormControl.TEXT;
    private static final FormControl SELECT = FormControl.SELECT;
    private static final FormControl RADIO = FormControl.RADIO;

    private final FormAnalysisRouter router = TestRouters.router((host, path) -> new NotRegistered(),
        (host, path) -> Decision.NO_POSITIVE_EVIDENCE, Unavailable::new, Unavailable::new,
        new InCodeLottePolicyProvider(new ProfileFields()));

    private static Map<String, FormControl> controls() {
        LinkedHashMap<String, FormControl> controls = new LinkedHashMap<String, FormControl>();
        controls.put("englishName", TEXT);
        controls.put("nationality", SELECT);
        controls.put("address", TEXT);
        controls.put("addressDetail", TEXT);
        controls.put("veteranRate", RADIO);
        controls.put("disability", RADIO);
        controls.put("militaryType", SELECT);
        controls.put("militaryBranch", SELECT);
        controls.put("militarySpecialty", SELECT);
        controls.put("militaryRank", SELECT);
        controls.put("serviceStartDate", TEXT);
        controls.put("serviceEndDate", TEXT);
        return controls;
    }

    private static Map<String, ValueBinding> expectedBindings() {
        LinkedHashMap<String, ValueBinding> expected = new LinkedHashMap<String, ValueBinding>();
        expected.put("englishName", new DerivedBinding(DerivedRecipe.ENGLISH_FULL_NAME_FAMILY_FIRST));
        expected.put("address", new DirectBinding("contact.contact.addressLine1"));
        expected.put("addressDetail", new DirectBinding("contact.contact.addressLine2"));
        expected.put("veteranRate", new LookupBinding("veteran.veteran.veteranStatus", Map.of("비대상", "비대상")));
        expected.put("disability", new DerivedBinding(DerivedRecipe.BOOLEAN_YN,
            "disability.disability.disabilityStatus", "대상", "비대상"));
        expected.put("militaryType", new LookupBinding("military.military.militaryType", Map.of(
            "현역병", "사병(전역(예정))", "공익근무요원", "공익근무요원(전역(예정))",
            "전문연구요원", "병역특례(전역(예정))", "산업기능요원", "병역특례(전역(예정))",
            "미필", "미필(미입대)", "면제", "면제")));
        expected.put("militaryBranch", new LookupBinding("military.military.militaryBranch", Map.of(
            "육군", "육군", "해군", "해군", "공군", "공군", "해병대", "해병", "의무경찰", "의경", "의무소방", "의무소방")));
        expected.put("militaryRank", new LookupBinding("military.military.militaryRank", Map.of(
            "이병", "이병", "일병", "일병", "상병", "상병", "병장", "병장")));
        expected.put("serviceStartDate", new DirectBinding("military.military.serviceStartDate"));
        expected.put("serviceEndDate", new DirectBinding("military.military.serviceEndDate"));
        return expected;
    }

    @Test
    void personalFieldsMapToTheirProfileKeysWithTheirWriteCommands() {
        List<FieldCandidate> fields = new ArrayList<FieldCandidate>();
        controls().forEach((key, control) -> fields.add(candidate(key, control)));

        FieldsAnalysisResponse response = new FieldsAnalysisService(router,
            new FieldsAnalysisMapper(new FieldInteractionPolicy(), new ProfileFields()), new ProfileFields(),
            (siteHost, sitePath) -> null).analyze(request(fields));

        assertThat(response.mode()).isEqualTo(FieldsAnalysisResponse.Mode.ADAPTER);
        Map<String, MatchedFieldAnalysis> mapped = response.fields().stream()
            .filter(MatchedFieldAnalysis.class::isInstance).map(MatchedFieldAnalysis.class::cast)
            .collect(Collectors.toMap(MatchedFieldAnalysis::candidateId, field -> field));
        assertThat(mapped.keySet()).containsExactlyInAnyOrderElementsOf(controls().keySet());
        expectedBindings().forEach((key, binding) ->
            assertThat(mapped.get(key).valueBinding()).as(key).isEqualTo(binding));
        LookupBinding nationality = (LookupBinding) mapped.get("nationality").valueBinding();
        assertThat(nationality.profileFieldKey()).isEqualTo("personal.personal.nationality");
        assertThat(nationality.optionMap()).containsEntry("대한민국", "대한민국");
        LookupBinding specialty = (LookupBinding) mapped.get("militarySpecialty").valueBinding();
        assertThat(specialty.profileFieldKey()).isEqualTo("military.military.militarySpecialty");
        assertThat(specialty.optionMap()).containsEntry("보병", "보병").containsEntry("헌병", "헌병")
            .containsEntry("통신병", "통신").containsEntry("기갑병", "기갑").doesNotContainKey("보병병");
        controls().forEach((key, control) -> {
            MatchedFieldAnalysis field = mapped.get(key);
            assertThat(field.mappingStatus()).as(key).isEqualTo(MappingStatus.ADAPTER_VERIFIED);
            assertThat(field.writePlan().command()).as(key).isEqualTo(command(control));
        });
    }

    @ParameterizedTest
    @CsvSource({
        "recruit.lotte.co.kr, /apply/list",
        "recruit.lotte.co.kr, /apply/write",
        "www.lotte.co.kr, /apply/write/*",
        "recruit.lotte.co.kr.example.com, /apply/write/*"
    })
    void otherLottePathsAndLookAlikeHostsKeepTheGenericRoute(String host, String path) {
        FieldsAnalysisRequest request = new FieldsAnalysisRequest(2, "fields", new Site(host, path),
            List.of(new Section(SECTION, null, null, List.of(candidate("englishName", TEXT)), null)));

        assertThat(router.route(request).kind()).isEqualTo(RouteKind.GENERIC);
    }

    @Test
    void theHostIsMatchedCaseInsensitivelyWithoutItsTrailingDot() {
        FieldsAnalysisRequest request = new FieldsAnalysisRequest(2, "fields", new Site("Recruit.Lotte.co.kr.", PATH),
            List.of(new Section(SECTION, null, null, List.of(candidate("englishName", TEXT)), null)));

        assertThat(router.route(request).kind()).isEqualTo(RouteKind.ADAPTER);
    }

    @Test
    void aPersonalSectionWithoutTheEnglishNameMatchesThePolicy() {
        assertThat(router.route(request(List.of(candidate("militaryType", SELECT)))).kind())
            .isEqualTo(RouteKind.ADAPTER);
    }

    @Test
    void thePersonalStepPreparesNothing() {
        PreparationAnalysisRequest request = new PreparationAnalysisRequest(2, "prep",
            new PreparationAnalysisRequest.Site(HOST, PATH),
            List.of(new PreparationAnalysisRequest.Section(SECTION, null, null, List.of(), null)));

        PreparationAnalysisResponse response = new PreparationAnalysisService(router).analyze(request);

        assertThat(response.mode()).isEqualTo(PreparationAnalysisResponse.Mode.ADAPTER);
        assertThat(response.preparationPlans()).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({
        "personal-field-in-history",
        "unknown-name",
        "unknown-name-without-english-name",
        "two-sections",
        "hidden-add"
    })
    void requestsOutsideOneStepAreStructureMismatches(String change) {
        String path = PATH;
        if (change.equals("hidden-add")) {
            PreparationAnalysisRequest hidden = new PreparationAnalysisRequest(2, "prep",
                new PreparationAnalysisRequest.Site(HOST, path),
                List.of(new PreparationAnalysisRequest.Section("lotte-history", null, null,
                    List.of(new ActionCandidate("c1", PreparationAnalysisRequest.FormElement.BUTTON,
                        PreparationAnalysisRequest.FormControl.BUTTON, PreparationAnalysisRequest.Visibility.HIDDEN,
                        null, "lotte.university.add", "lotte.university.add", null, null, null)), null)));
            assertThat(router.route(hidden).kind()).isEqualTo(RouteKind.STRUCTURE_MISMATCH);
            return;
        }
        List<Section> sections = switch (change) {
            case "personal-field-in-history" -> List.of(new Section("lotte-history", null, null,
                List.of(candidate("englishName", TEXT)), null));
            case "unknown-name" -> List.of(new Section(SECTION, null, null,
                List.of(candidate("englishName", TEXT), candidate("hobby", TEXT)), null));
            case "unknown-name-without-english-name" -> List.of(new Section(SECTION, null, null,
                List.of(candidate("militaryType", SELECT), candidate("hobby", TEXT)), null));
            default -> List.of(new Section(SECTION, null, null, List.of(candidate("englishName", TEXT)), null),
                new Section("lotte-history", null, null, List.of(), null));
        };

        assertThat(router.route(new FieldsAnalysisRequest(2, "fields", new Site(HOST, path), sections)).kind())
            .as(change).isEqualTo(RouteKind.STRUCTURE_MISMATCH);
    }

    @Test
    void theUniversityAddIsAnsweredWithAnAddRepeatableGroupPlan() {
        PreparationAnalysisRequest request = new PreparationAnalysisRequest(2, "prep",
            new PreparationAnalysisRequest.Site(HOST, PATH),
            List.of(new PreparationAnalysisRequest.Section("lotte-history", null, null,
                List.of(action("c1", "lotte.university.add")), null)));

        PreparationAnalysisResponse response = new PreparationAnalysisService(router).analyze(request);

        assertThat(response.mode()).isEqualTo(PreparationAnalysisResponse.Mode.ADAPTER);
        AddRepeatableGroupPlan plan = (AddRepeatableGroupPlan) response.preparationPlans().getFirst();
        assertThat(plan.actionCandidateId()).isEqualTo("c1");
        assertThat(plan.command()).isEqualTo(PreparationAnalysisResponse.Command.ADD_REPEATABLE_GROUP);
    }

    private static WriteCommand command(FormControl control) {
        if (control == SELECT) return WriteCommand.SELECT_OPTION;
        if (control == RADIO) return WriteCommand.CHECK_RADIO;
        return WriteCommand.SET_TEXT;
    }

    private static FieldsAnalysisRequest request(List<FieldCandidate> fields) {
        return new FieldsAnalysisRequest(2, "fields", new Site(HOST, PATH),
            List.of(new Section(SECTION, null, null, fields, null)));
    }

    private static FieldCandidate candidate(String key, FormControl control) {
        FormElement element = control == SELECT ? FormElement.SELECT : FormElement.INPUT;
        List<FieldsAnalysisRequest.Option> options = control == TEXT ? null
            : List.of(new FieldsAnalysisRequest.Option("a", "대상"), new FieldsAnalysisRequest.Option("b", "비대상"));
        String name = "lotte.personal." + key;
        return new FieldCandidate(key, element, control, Visibility.VISIBLE, null, name, name,
            null, null, null, null, options);
    }

    private static ActionCandidate action(String id, String name) {
        return new ActionCandidate(id, PreparationAnalysisRequest.FormElement.BUTTON,
            PreparationAnalysisRequest.FormControl.BUTTON, PreparationAnalysisRequest.Visibility.VISIBLE, null,
            name, name, null, null, null);
    }
}
