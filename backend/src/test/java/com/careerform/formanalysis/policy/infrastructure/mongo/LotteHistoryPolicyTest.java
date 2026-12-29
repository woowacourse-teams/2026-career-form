package com.careerform.formanalysis.policy.infrastructure.mongo;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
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

/** 롯데 지원서 이력사항 단계(섹션 {@code lotte-history})의 경력·프로젝트 행. */
class LotteHistoryPolicyTest {
    private static final String HOST = "recruit.lotte.co.kr";
    private static final String PATH = "/apply/write/*";
    private static final String SECTION = "lotte-history";
    private static final FormControl TEXT = FormControl.TEXT;
    private static final FormControl SELECT = FormControl.SELECT;
    private static final FormControl TEXTAREA = FormControl.TEXTAREA;

    private final FormAnalysisRouter router = TestRouters.router((host, path) -> new NotRegistered(),
        (host, path) -> Decision.NO_POSITIVE_EVIDENCE, Unavailable::new, Unavailable::new,
        new InCodeLottePolicyProvider(new ProfileFields()));

    private static Map<String, FormControl> rowControls() {
        LinkedHashMap<String, FormControl> controls = new LinkedHashMap<String, FormControl>();
        controls.put("career.companyName", TEXT);
        controls.put("career.employmentStatus", SELECT);
        controls.put("career.startMonth", TEXT);
        controls.put("career.endMonth", TEXT);
        controls.put("career.terminationReason", TEXT);
        controls.put("career.employmentType", SELECT);
        controls.put("career.department", TEXT);
        controls.put("career.responsibilities", TEXTAREA);
        controls.put("project.name", TEXT);
        controls.put("project.details", TEXTAREA);
        controls.put("project.organization", TEXT);
        controls.put("project.startMonth", TEXT);
        controls.put("project.endMonth", TEXT);
        controls.put("project.role", TEXT);
        return controls;
    }

    private static Map<String, ValueBinding> expectedBindings() {
        LinkedHashMap<String, ValueBinding> expected = new LinkedHashMap<String, ValueBinding>();
        expected.put("career.companyName", new DirectBinding("careers.career.companyName"));
        expected.put("career.employmentStatus", new LookupBinding("careers.career.employmentStatus",
            Map.of("재직중", "재직", "퇴직", "퇴직")));
        expected.put("career.startMonth", new DirectBinding("careers.career.startDate"));
        expected.put("career.endMonth", new DirectBinding("careers.career.endDate"));
        expected.put("career.terminationReason", new DirectBinding("careers.career.terminationReason"));
        expected.put("career.employmentType", new LookupBinding("careers.career.employmentType", Map.of(
            "정규", "정규직", "계약", "계약직", "인턴", "인턴", "파견", "파견직", "프리랜서", "프리랜서",
            "병역특례", "병역특례", "개인사업", "개인사업자")));
        expected.put("career.department", new DirectBinding("careers.career.department"));
        expected.put("career.responsibilities", new DirectBinding("careers.career.responsibilities"));
        expected.put("project.name", new DirectBinding("projects.project.projectName"));
        expected.put("project.details", new DirectBinding("projects.project.activityDetails"));
        expected.put("project.organization", new DirectBinding("projects.project.organization"));
        expected.put("project.startMonth", new DirectBinding("projects.project.startDate"));
        expected.put("project.endMonth", new DirectBinding("projects.project.endDate"));
        expected.put("project.role", new DirectBinding("projects.project.role"));
        return expected;
    }

    @Test
    void everyCareerAndProjectRowMapsToItsProfileKeys() {
        List<FieldCandidate> fields = new ArrayList<FieldCandidate>();
        for (int row : List.of(0, 9)) {
            rowControls().forEach((key, control) -> fields.add(candidate(row, key, control)));
        }

        FieldsAnalysisResponse response = analyze(fields);

        assertThat(response.mode()).isEqualTo(FieldsAnalysisResponse.Mode.ADAPTER);
        Map<String, MatchedFieldAnalysis> mapped = response.fields().stream()
            .filter(MatchedFieldAnalysis.class::isInstance).map(MatchedFieldAnalysis.class::cast)
            .collect(Collectors.toMap(MatchedFieldAnalysis::candidateId, field -> field));
        assertThat(mapped).hasSize(fields.size());
        for (int row : List.of(0, 9)) {
            expectedBindings().forEach((key, binding) -> {
                MatchedFieldAnalysis field = mapped.get(row + "." + key);
                assertThat(field.valueBinding()).as(key).isEqualTo(binding);
                assertThat(field.mappingStatus()).as(key).isEqualTo(MappingStatus.ADAPTER_VERIFIED);
                assertThat(field.writePlan().command()).as(key)
                    .isEqualTo(rowControls().get(key) == SELECT ? WriteCommand.SELECT_OPTION : WriteCommand.SET_TEXT);
            });
        }
    }

    private static Map<String, ValueBinding> universityBindings() {
        LinkedHashMap<String, ValueBinding> expected = new LinkedHashMap<String, ValueBinding>();
        expected.put("school", new DirectBinding("education.university.schoolName"));
        expected.put("major", new DirectBinding("education.university.majorName"));
        expected.put("entranceMonth", new DirectBinding("education.university.startDate"));
        expected.put("graduationMonth", new DirectBinding("education.university.endDate"));
        expected.put("gpa", new DirectBinding("education.university.gpaScore"));
        expected.put("credits", new DirectBinding("education.university.totalCredits"));
        expected.put("entranceType", new LookupBinding("education.university.transferStatus",
            Map.of("비해당", "입학", "해당", "편입")));
        expected.put("graduationType", new LookupBinding("education.university.completionStatus",
            Map.of("졸업예정", "졸업예정", "졸업", "졸업", "수료", "수료")));
        expected.put("gpaScale", new LookupBinding("education.university.gpaScale",
            Map.of("4.00", "4.0 만점", "4.30", "4.3 만점", "4.50", "4.5 만점", "100.00", "100 만점")));
        return expected;
    }

    /** 전문대학 칸에는 없는 복수전공·부전공까지 담은 대학교 행. */
    private static Map<String, ValueBinding> universityRowBindings() {
        Map<String, ValueBinding> expected = universityBindings();
        expected.put("secondMajor", new DirectBinding("education.university.additionalMajorName"));
        expected.put("minor", new DirectBinding("education.university.minorName"));
        return expected;
    }

    @Test
    void everyUniversityRowMapsToItsProfileKeys() {
        List<FieldCandidate> fields = new ArrayList<FieldCandidate>();
        for (int row : List.of(0, 2)) {
            universityRowBindings().forEach((key, binding) -> fields.add(candidate(row, "university." + key,
                binding instanceof LookupBinding ? SELECT : TEXT)));
        }

        FieldsAnalysisResponse response = analyze(fields);

        assertThat(response.mode()).isEqualTo(FieldsAnalysisResponse.Mode.ADAPTER);
        Map<String, MatchedFieldAnalysis> mapped = response.fields().stream()
            .filter(MatchedFieldAnalysis.class::isInstance).map(MatchedFieldAnalysis.class::cast)
            .collect(Collectors.toMap(MatchedFieldAnalysis::candidateId, field -> field));
        assertThat(mapped).hasSize(fields.size());
        for (int row : List.of(0, 2)) {
            universityRowBindings().forEach((key, binding) ->
                assertThat(mapped.get(row + ".university." + key).valueBinding()).as(key).isEqualTo(binding));
        }
    }

    private static Map<String, String> schoolRegions() {
        LinkedHashMap<String, String> regions = new LinkedHashMap<String, String>();
        List.of(List.of("seoul", "서울", "서울특별시"), List.of("busan", "부산", "부산광역시"),
            List.of("daegu", "대구", "대구광역시"), List.of("incheon", "인천", "인천광역시"),
            List.of("gwangju", "광주", "광주광역시"), List.of("daejeon", "대전", "대전광역시"),
            List.of("ulsan", "울산", "울산광역시"), List.of("sejong", "세종", "세종특별자치시"),
            List.of("gyeonggi", "경기", "경기도"), List.of("gangwon", "강원", "강원도"),
            List.of("chungbuk", "충북", "충청북도"), List.of("chungnam", "충남", "충청남도"),
            List.of("jeonbuk", "전북", "전라북도"), List.of("jeonnam", "전남", "전라남도"),
            List.of("gyeongbuk", "경북", "경상북도"), List.of("gyeongnam", "경남", "경상남도"),
            List.of("jeju", "제주", "제주특별자치도")).forEach(region -> {
                regions.put("region:" + region.get(0), region.get(2));
                regions.put(region.get(1), region.get(2));
            });
        return regions;
    }

    private static Map<String, ValueBinding> graduateBindings() {
        String profile = "education.graduateSchool.";
        LinkedHashMap<String, ValueBinding> expected = new LinkedHashMap<String, ValueBinding>();
        expected.put("school", new DirectBinding(profile + "schoolName"));
        expected.put("major", new DirectBinding(profile + "majorName"));
        expected.put("entranceMonth", new DirectBinding(profile + "startDate"));
        expected.put("graduationMonth", new DirectBinding(profile + "endDate"));
        expected.put("gpa", new DirectBinding(profile + "gpaScore"));
        expected.put("entranceType", new LookupBinding(profile + "admissionType",
            Map.of("입학", "입학", "신입학", "입학", "편입", "편입", "편입학", "편입")));
        expected.put("graduationType", new LookupBinding(profile + "completionStatus",
            Map.of("졸업예정", "졸업예정", "졸업", "졸업", "수료", "수료")));
        expected.put("gpaScale", new LookupBinding(profile + "gpaScale", Map.of("4.0", "4.0 만점", "4.00", "4.0 만점",
            "4.3", "4.3 만점", "4.30", "4.3 만점", "4.5", "4.5 만점", "4.50", "4.5 만점", "100", "100 만점",
            "100.00", "100 만점")));
        expected.put("thesisTitle", new DirectBinding(profile + "thesisTitle"));
        expected.put("thesisSummary", new DirectBinding(profile + "thesisSummary"));
        return expected;
    }

    /** 행 추가가 없는 학력 칸(최종학력·고등학교·전문대학·대학원 석사·박사)의 그룹.키 → 바인딩. */
    private static Map<String, ValueBinding> singleRowEducationBindings() {
        LinkedHashMap<String, ValueBinding> expected = new LinkedHashMap<String, ValueBinding>();
        expected.put("finalEducation.level", new LookupBinding("education.university.latestEducationType",
            Map.of("고등학교", "고등학교", "전문대학(전문학사)", "전문학사", "대학(학사)", "학사",
                "대학원(석사)", "석사", "대학원(박사)", "박사")));
        expected.put("compensation.salary", new DirectBinding("compensation.compensation.desiredSalary"));
        expected.put("compensation.position", new LookupBinding("compensation.compensation.desiredPosition",
            Stream.of("사장", "부사장", "전무", "상무", "S", "M", "SA", "A", "JA", "GL5", "GL4", "GL3", "GL2", "GL1")
                .collect(Collectors.toMap(label -> label, label -> label))));
        expected.put("highSchool.school", new DirectBinding("education.highSchool.schoolName"));
        expected.put("highSchool.graduationMonth", new DirectBinding("education.highSchool.endDate"));
        expected.put("highSchool.location", new LookupBinding("education.highSchool.schoolRegion", schoolRegions()));
        universityBindings().forEach((key, binding) -> expected.put("college." + key, binding));
        graduateBindings().forEach((key, binding) -> expected.put("master." + key, binding));
        graduateBindings().forEach((key, binding) -> expected.put("doctor." + key, binding));
        return expected;
    }

    @Test
    void everySingleRowEducationFieldMapsToItsProfileKey() {
        Map<String, FormControl> controls = new LinkedHashMap<String, FormControl>();
        singleRowEducationBindings().forEach((key, binding) -> controls.put(key,
            binding instanceof LookupBinding ? SELECT : key.endsWith(".thesisSummary") ? TEXTAREA : TEXT));
        List<FieldCandidate> fields = new ArrayList<FieldCandidate>();
        controls.forEach((key, control) -> fields.add(candidate(0, key, control)));

        FieldsAnalysisResponse response = analyze(fields);

        assertThat(response.mode()).isEqualTo(FieldsAnalysisResponse.Mode.ADAPTER);
        Map<String, MatchedFieldAnalysis> mapped = response.fields().stream()
            .filter(MatchedFieldAnalysis.class::isInstance).map(MatchedFieldAnalysis.class::cast)
            .collect(Collectors.toMap(MatchedFieldAnalysis::candidateId, field -> field));
        assertThat(mapped).hasSize(fields.size());
        singleRowEducationBindings().forEach((key, binding) -> {
            MatchedFieldAnalysis field = mapped.get("0." + key);
            assertThat(field.valueBinding()).as(key).isEqualTo(binding);
            assertThat(field.mappingStatus()).as(key).isEqualTo(MappingStatus.ADAPTER_VERIFIED);
            assertThat(field.writePlan().command()).as(key)
                .isEqualTo(controls.get(key) == SELECT ? WriteCommand.SELECT_OPTION : WriteCommand.SET_TEXT);
        });
        assertThat(router.route(request(List.of(candidate(1, "highSchool.school", TEXT)))).kind())
            .isEqualTo(RouteKind.STRUCTURE_MISMATCH);
    }

    @Test
    void everyLanguageRowMapsToItsProfileKeys() {
        Map<String, String> expected = Map.of("language", "languages.languageTest.language",
            "testName", "languages.languageTest.testName",
            "score", "languages.languageTest.grade",
            "acquisitionDate", "languages.languageTest.acquisitionDate");
        List<FieldCandidate> fields = new ArrayList<FieldCandidate>();
        for (int row : List.of(0, 2)) {
            expected.keySet().forEach(key -> fields.add(candidate(row, "language." + key, TEXT)));
        }

        FieldsAnalysisResponse response = analyze(fields);

        Map<String, MatchedFieldAnalysis> mapped = response.fields().stream()
            .filter(MatchedFieldAnalysis.class::isInstance).map(MatchedFieldAnalysis.class::cast)
            .collect(Collectors.toMap(MatchedFieldAnalysis::candidateId, field -> field));
        assertThat(mapped).hasSize(fields.size());
        for (int row : List.of(0, 2)) {
            expected.forEach((key, profile) -> assertThat(mapped.get(row + ".language." + key).valueBinding())
                .as(key).isEqualTo(new DirectBinding(profile)));
        }
        assertThat(router.route(request(List.of(candidate(3, "language.testName", TEXT)))).kind())
            .isEqualTo(RouteKind.STRUCTURE_MISMATCH);
    }

    @Test
    void everyCertificateRowMapsToItsProfileKeys() {
        Map<String, String> expected = Map.of("name", "certifications.certificate.name",
            "issuer", "certifications.certificate.issuer",
            "acquisitionDate", "certifications.certificate.acquisitionDate",
            "registrationNo", "certifications.certificate.registrationNo");
        List<FieldCandidate> fields = new ArrayList<FieldCandidate>();
        for (int row : List.of(0, 2)) {
            expected.keySet().forEach(key -> fields.add(candidate(row, "certificate." + key, TEXT)));
        }

        FieldsAnalysisResponse response = analyze(fields);

        Map<String, MatchedFieldAnalysis> mapped = response.fields().stream()
            .filter(MatchedFieldAnalysis.class::isInstance).map(MatchedFieldAnalysis.class::cast)
            .collect(Collectors.toMap(MatchedFieldAnalysis::candidateId, field -> field));
        assertThat(mapped).hasSize(fields.size());
        for (int row : List.of(0, 2)) {
            expected.forEach((key, profile) -> assertThat(mapped.get(row + ".certificate." + key).valueBinding())
                .as(key).isEqualTo(new DirectBinding(profile)));
        }
        assertThat(router.route(request(List.of(candidate(3, "certificate.name", TEXT)))).kind())
            .isEqualTo(RouteKind.STRUCTURE_MISMATCH);
    }

    @Test
    void aFourthUniversityRowIsAStructureMismatch() {
        assertThat(router.route(request(List.of(candidate(3, "university.school", TEXT)))).kind())
            .isEqualTo(RouteKind.STRUCTURE_MISMATCH);
    }

    @ParameterizedTest
    @CsvSource({"career, 10", "project, 10", "career, -1"})
    void rowsOutsideTheScreenLimitAreStructureMismatches(String group, int row) {
        String key = group.equals("career") ? "career.companyName" : "project.name";

        assertThat(router.route(request(List.of(candidate(row, key, TEXT)))).kind())
            .isEqualTo(RouteKind.STRUCTURE_MISMATCH);
    }

    @Test
    void theSameRowFieldTwiceIsAStructureMismatch() {
        assertThat(router.route(request(List.of(candidate(0, "career.companyName", TEXT),
            candidate(0, "career.companyName", TEXT)))).kind()).isEqualTo(RouteKind.STRUCTURE_MISMATCH);
    }

    @Test
    void careerAndProjectAddsAreAnsweredWithAddRepeatableGroupPlans() {
        PreparationAnalysisRequest request = new PreparationAnalysisRequest(2, "prep",
            new PreparationAnalysisRequest.Site(HOST, PATH),
            List.of(new PreparationAnalysisRequest.Section(SECTION, null, null,
                List.of(action("c1", "lotte.career.add"), action("c2", "lotte.project.add"),
                    action("c3", "lotte.certificate.add"), action("c4", "lotte.language.add")), null)));

        PreparationAnalysisResponse response = new PreparationAnalysisService(router).analyze(request);

        assertThat(response.mode()).isEqualTo(PreparationAnalysisResponse.Mode.ADAPTER);
        assertThat(response.preparationPlans()).hasSize(4).allSatisfy(plan -> assertThat(
            ((AddRepeatableGroupPlan) plan).command()).isEqualTo(PreparationAnalysisResponse.Command.ADD_REPEATABLE_GROUP));
        assertThat(response.preparationPlans().stream()
            .map(plan -> ((AddRepeatableGroupPlan) plan).actionCandidateId()))
            .containsExactlyInAnyOrder("c1", "c2", "c3", "c4");
    }

    private FieldsAnalysisResponse analyze(List<FieldCandidate> fields) {
        return new FieldsAnalysisService(router,
            new FieldsAnalysisMapper(new FieldInteractionPolicy(), new ProfileFields()), new ProfileFields(),
            (siteHost, sitePath) -> null).analyze(request(fields));
    }

    private static FieldsAnalysisRequest request(List<FieldCandidate> fields) {
        return new FieldsAnalysisRequest(2, "fields", new Site(HOST, PATH),
            List.of(new Section(SECTION, null, null, fields, null)));
    }

    private static FieldCandidate candidate(int row, String key, FormControl control) {
        FormElement element = control == SELECT ? FormElement.SELECT
            : control == TEXTAREA ? FormElement.TEXTAREA : FormElement.INPUT;
        List<FieldsAnalysisRequest.Option> options = control == SELECT
            ? List.of(new FieldsAnalysisRequest.Option("1", "재직"), new FieldsAnalysisRequest.Option("2", "퇴직"))
            : null;
        String[] parts = key.split("\\.", 2);
        String name = "lotte." + parts[0] + "." + row + "." + parts[1];
        return new FieldCandidate(row + "." + key, element, control, Visibility.VISIBLE, null, name, name,
            null, null, null, null, options);
    }

    private static ActionCandidate action(String id, String name) {
        return new ActionCandidate(id, PreparationAnalysisRequest.FormElement.BUTTON,
            PreparationAnalysisRequest.FormControl.BUTTON, PreparationAnalysisRequest.Visibility.VISIBLE, null,
            name, name, null, null, null);
    }
}
