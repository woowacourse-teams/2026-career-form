package com.careerform.formanalysis.policy.infrastructure.mongo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.careerform.formanalysis.common.domain.match.Match;
import com.careerform.formanalysis.common.domain.match.NoMatch;
import com.careerform.formanalysis.common.domain.binding.ButtonOptionBinding;
import com.careerform.formanalysis.common.domain.binding.DerivedBinding;
import com.careerform.formanalysis.common.domain.binding.DerivedRecipe;
import com.careerform.formanalysis.common.domain.binding.DirectBinding;
import com.careerform.formanalysis.common.domain.binding.LookupBinding;
import com.careerform.formanalysis.policy.infrastructure.mongo.FormAnalysisPolicyDocument;
import com.careerform.formanalysis.policy.infrastructure.mongo.FormAnalysisCompanyMongoRepository;
import com.careerform.formanalysis.policy.infrastructure.mongo.FormAnalysisPolicyMongoRepository;
import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy;
import com.careerform.formanalysis.adapter.field.application.resolver.StoredPolicyFieldMappingResolver;
import com.careerform.formanalysis.adapter.preparation.application.resolver.StoredPolicyPreparationResolver;
import com.careerform.formanalysis.adapter.preparation.application.resolver.PreparationResolver;
import com.careerform.formanalysis.adapter.field.application.resolver.FieldMappingResolver;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.FieldCandidate;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.FormControl;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.FormElement;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.Visibility;
import com.careerform.formanalysis.policy.infrastructure.mongo.seed.LocalCompanyFormPolicySeeder;

class AutofillRegressionPolicyTest {

    @Test
    void mapsExactHyundaiMilitaryAndVeteranButtonsToVerifiedDisplayAndCodes() {
        var request = new FieldsAnalysisRequest(2, "hyundai-military-buttons",
            new FieldsAnalysisRequest.Site("talent.hyundai.com", "/apply/applyWrite.hc"),
            List.of(new FieldsAnalysisRequest.Section("section-root", null, null, List.of(
                field("military-status", "milCd", null, FormControl.BUTTON),
                field("exemption-reason", "milExcptCd", null, FormControl.BUTTON),
                field("rank", "milRank", null, FormControl.BUTTON),
                field("branch", "milDitinc", null, FormControl.BUTTON),
                field("veteran-status", "branchYn", null, FormControl.BUTTON),
                field("veteran-relation", "branchRel", null, FormControl.BUTTON)
            ), null)));

        assertThat(new StoredPolicyFieldMappingResolver(policy("hyundai")).resolve(request).results())
            .containsExactly(
                buttonMatch("military-status", "military.military.militaryStatus",
                    Map.of("군필", "필", "만기전역", "필", "미필", "미필", "면제", "면제", "비대상", "비대상(여성/해외국적)"),
                    Map.of("필", "1", "미필", "2", "면제", "5", "비대상(여성/해외국적)", "7")),
                buttonMatch("exemption-reason", "military.military.exemptionReason",
                    Map.of("신체문제", "신체문제", "생계곤란", "생계곤란", "기타사유", "기타사유", "전시근로역", "전시근로역"),
                    Map.of("신체문제", "01", "생계곤란", "02", "기타사유", "03", "전시근로역", "04")),
                buttonMatch("rank", "military.military.militaryRank",
                    Map.of("병장", "병장", "상병", "상병", "일병", "일병", "이병", "이병"),
                    Map.of("병장", "41", "상병", "42", "일병", "43", "이병", "44")),
                buttonMatch("branch", "military.military.militaryBranch",
                    Map.of("육군", "육군", "해군", "해군", "공군", "공군", "해병대", "해병대"),
                    Map.of("육군", "1", "해군", "2", "공군", "3", "해병대", "4")),
                buttonMatch("veteran-status", "veteran.veteran.veteranStatus",
                    Map.of("대상", "예", "비대상", "아니오"), Map.of("예", "Y", "아니오", "N")),
                buttonMatch("veteran-relation", "veteran.veteran.veteranRelation",
                    Map.of("본인", "대상(본인)", "가족", "대상(가족)", "유족", "대상(유족)"),
                    Map.of("대상(본인)", "1", "대상(가족)", "2", "대상(유족)", "3"))
            );
    }

    @Test
    void mapsHyundaiMilitaryDatesAndVeteranNumberOnlyWithTheirExactDomIds() {
        var request = new FieldsAnalysisRequest(2, "hyundai-military-details",
            new FieldsAnalysisRequest.Site("talent.hyundai.com", "/apply/applyWrite.hc"),
            List.of(new FieldsAnalysisRequest.Section("section-root", null, null, List.of(
                field("start", "milStartDt", "milStartDt", FormControl.TEXT),
                field("end", "milEndDt", "milEndDt", FormControl.TEXT),
                field("number", "branchNo", "branchNo", FormControl.TEXT),
                field("wrong-start-id", "otherStart", "milStartDt", FormControl.TEXT),
                field("wrong-number-id", "otherNumber", "branchNo", FormControl.TEXT)
            ), null)));

        assertThat(new StoredPolicyFieldMappingResolver(policy("hyundai")).resolve(request).results())
            .containsExactly(
                Match.of("start", new DerivedBinding(
                    DerivedRecipe.YEAR_MONTH,
                    "military.military.serviceStartDate", null, null
                )),
                Match.of("end", new DerivedBinding(
                    DerivedRecipe.YEAR_MONTH,
                    "military.military.serviceEndDate", null, null
                )),
                Match.of(
                    "number", "veteran.veteran.veteranNumber"
                ),
                new NoMatch("wrong-start-id"),
                new NoMatch("wrong-number-id")
            );
    }

    @Test
    void mapsOnlyObservedHyundaiDisabilityButtonsWithAllowedBindingsAndCodes() {
        var request = new FieldsAnalysisRequest(2, "hyundai-disability-buttons",
            new FieldsAnalysisRequest.Site("talent.hyundai.com", "/apply/applyWrite.hc"),
            List.of(new FieldsAnalysisRequest.Section("section-root", null, null, List.of(
                field("status", "injuryYn", null, FormControl.BUTTON),
                field("grade", "injuryGrade", null, FormControl.BUTTON),
                field("type", "injuryType", null, FormControl.BUTTON),
                field("details", "injuryCont", "injuryCont", FormControl.TEXT),
                field("wrong-control", "injuryYn", null, FormControl.TEXT)
            ), null)));

        var resolution = new StoredPolicyFieldMappingResolver(policy("hyundai")).resolve(request);

        assertThat(resolution.results()).containsExactly(
            buttonMatch("status", "disability.disability.disabilityStatus",
                Map.of("대상", "예", "비대상", "아니오"), Map.of("예", "Y", "아니오", "N")),
            buttonMatch("grade", "disability.disability.disabilityGrade", Map.ofEntries(
                Map.entry("중증", "심한 장애인"), Map.entry("심한 장애인", "심한 장애인"),
                Map.entry("경증", "심하지 않은 장애인"), Map.entry("심하지 않은 장애인", "심하지 않은 장애인")
            ), Map.of("심한 장애인", "10", "심하지 않은 장애인", "11")),
            buttonMatch("type", "disability.disability.disabilityType", Map.ofEntries(
                Map.entry("지체장애", "지체장애"), Map.entry("뇌병변장애", "뇌병변장애"),
                Map.entry("시각장애", "시각장애"), Map.entry("청각장애", "청각장애"),
                Map.entry("언어장애", "언어장애"), Map.entry("지적장애", "지적장애"),
                Map.entry("정신장애", "정신장애"), Map.entry("자폐성장애", "자폐성장애"),
                Map.entry("신장장애", "신장장애"), Map.entry("심장장애", "심장장애"),
                Map.entry("호흡기장애", "호흡기장애"), Map.entry("간장애", "간장애"),
                Map.entry("안면장애", "안면장애"), Map.entry("장루요루장애", "장루요루장애"),
                Map.entry("뇌전증장애", "뇌전증장애"), Map.entry("췌장장애", "췌장장애"),
                Map.entry("상이등급(국가유공)", "상이등급(국가유공)")
            ), Map.ofEntries(
                Map.entry("지체장애", "10"), Map.entry("뇌병변장애", "20"), Map.entry("시각장애", "30"),
                Map.entry("청각장애", "40"), Map.entry("언어장애", "50"), Map.entry("지적장애", "60"),
                Map.entry("정신장애", "70"), Map.entry("자폐성장애", "80"), Map.entry("신장장애", "90"),
                Map.entry("심장장애", "A0"), Map.entry("호흡기장애", "B0"), Map.entry("간장애", "C0"),
                Map.entry("안면장애", "D0"), Map.entry("장루요루장애", "E0"), Map.entry("뇌전증장애", "F0"),
                Map.entry("췌장장애", "H0"), Map.entry("상이등급(국가유공)", "G0")
            )),
            new NoMatch("details"),
            new NoMatch("wrong-control")
        );
        assertThat(new ProfileFields().policyOf("disability.disability.disabilityStatus"))
            .contains(com.careerform.formanalysis.common.domain.decision.AutofillPolicy.ALLOWED);
        assertThat(new ProfileFields().policyOf("disability.disability.disabilityGrade"))
            .contains(com.careerform.formanalysis.common.domain.decision.AutofillPolicy.ALLOWED);
        assertThat(new ProfileFields().policyOf("disability.disability.disabilityType"))
            .contains(com.careerform.formanalysis.common.domain.decision.AutofillPolicy.ALLOWED);
    }

    @Test
    void preparesOnlyTheExactMilitaryTargetRadioThenTheStatusSelect() {
        var request = new PreparationAnalysisRequest(2, "military-chain",
            new PreparationAnalysisRequest.Site("www.skcareers.com", "/Application/Index/{postingId}"),
            List.of(new PreparationAnalysisRequest.Section("section-1", null, null, List.of(
                radioAction("target", "prsMilitarySvcYN", "대상"),
                radioAction("non-target", "prsMilitarySvcYN", "비대상"),
                radioAction("similar", "otherMilitarySvcYN", "대상"),
                new PreparationAnalysisRequest.ActionCandidate("status",
                    PreparationAnalysisRequest.FormElement.SELECT,
                    PreparationAnalysisRequest.FormControl.SELECT,
                    PreparationAnalysisRequest.Visibility.VISIBLE, "대상 분류",
                    "prsMilitarySvcStatus", "prsMilitarySvcStatus", null, null, null, null)
            ), null)));
        assertThat(new StoredPolicyPreparationResolver(policy("sk")).resolve(request).results())
            .containsExactly(
                new PreparationResolver.SelectOptionAction("target", "military.military.militaryStatus",
                    "대상", "section-1", List.of("prsMilitarySvcStatus"),
                    List.of("군필", "미필", "면제", "복무중"), null),
                new PreparationResolver.NoAction("non-target"),
                new PreparationResolver.NoAction("similar"),
                new PreparationResolver.SelectOptionAction("status", "military.military.militaryStatus",
                    null, "section-1", null, List.of("군필", "미필", "면제", "복무중"), null)
            );
    }

    @Test
    void mapsMilitaryTargetStatusWithoutInventingUnsupportedDetails() {
        var request = new FieldsAnalysisRequest(2, "military-fields",
            new FieldsAnalysisRequest.Site("www.skcareers.com", "/Application/Index/{postingId}"),
            List.of(new FieldsAnalysisRequest.Section("section-1", null, null, List.of(
                field("target", null, "prsMilitarySvcYN", FormControl.RADIO),
                field("specialty", "prsMilitarySvcSpecialty", "prsMilitarySvcSpecialty", FormControl.TEXT),
                field("discharge", "prsMilitarySvcDischargeType", "prsMilitarySvcDischargeType", FormControl.TEXT),
                field("veteran-type", "prsVeteranBenefitType", "prsVeteranBenefitType", FormControl.TEXT)
            ), null)));
        assertThat(new StoredPolicyFieldMappingResolver(policy("sk")).resolve(request).results())
            .containsExactly(
                Match.of("target", new LookupBinding(
                    "military.military.militaryStatus", Map.of(
                        "군필", "대상", "미필", "대상", "면제", "대상", "복무중", "대상", "비대상", "비대상"
                    )
                )),
                new NoMatch("specialty"),
                new NoMatch("discharge"),
                new NoMatch("veteran-type")
            );
    }

    private PreparationAnalysisRequest.ActionCandidate radioAction(String id, String name, String label) {
        return new PreparationAnalysisRequest.ActionCandidate(id,
            PreparationAnalysisRequest.FormElement.INPUT, PreparationAnalysisRequest.FormControl.RADIO,
            PreparationAnalysisRequest.Visibility.VISIBLE, label, null, name, null, null, null, null);
    }

    private Match buttonMatch(
        String candidateId,
        String profileFieldKey,
        Map<String, String> optionMap,
        Map<String, String> optionCodeMap
    ) {
        return Match.of(candidateId,
            new ButtonOptionBinding(profileFieldKey, optionMap, optionCodeMap));
    }

    @Test
    void preparesOnlyExactSkVeteranAndDisabilityTargetRadios() {
        var request = new PreparationAnalysisRequest(2, "sk-sensitive-radios",
            new PreparationAnalysisRequest.Site("www.skcareers.com", "/Application/Index/{postingId}"),
            List.of(new PreparationAnalysisRequest.Section("section-1", null, null, List.of(
                radioAction("veteran", "prsVeteranBenefitYN", "대상"),
                radioAction("disability", "prsDisabledYN", "대상"),
                new PreparationAnalysisRequest.ActionCandidate("wrong-disability-name",
                    PreparationAnalysisRequest.FormElement.INPUT,
                    PreparationAnalysisRequest.FormControl.RADIO,
                    PreparationAnalysisRequest.Visibility.VISIBLE, "대상",
                    "prsDisabledYN", "otherDisabledYN", null, null, null, null)
            ), null)));

        assertThat(new StoredPolicyPreparationResolver(policy("sk")).resolve(request).results())
            .containsExactly(
                new PreparationResolver.SelectOptionAction("veteran", "veteran.veteran.veteranStatus",
                    "대상", "section-1", List.of("prsVeteranBenefitNumber", "prsVeteranBenefitRelation"), null, null),
                new PreparationResolver.SelectOptionAction("disability", "disability.disability.disabilityStatus",
                    "대상", "section-1", List.of("prsDisabledType", "prsDisabledTypeDtl"),
                    List.of("장애", "예", "대상", "해당", "있음"), null),
                new PreparationResolver.NoAction("wrong-disability-name")
            );
    }

    @Test
    void mapsOnlyTheExactSkDisabilityGradeSelectToObservedSeverityLabels() {
        var request = new FieldsAnalysisRequest(2, "sk-disability-grade",
            new FieldsAnalysisRequest.Site("www.skcareers.com", "/Application/Index/{postingId}"),
            List.of(new FieldsAnalysisRequest.Section("section-1", null, null, List.of(
                selectField("grade", "prsDisabledType", "prsDisabledType"),
                selectField("wrong-name", "prsDisabledType", "otherDisabledType"),
                field("wrong-control", "prsDisabledType", "prsDisabledType", FormControl.TEXT)
            ), null)));

        assertThat(new StoredPolicyFieldMappingResolver(policy("sk")).resolve(request).results())
            .containsExactly(
                Match.of("grade", new LookupBinding(
                    "disability.disability.disabilityGrade",
                    Map.of(
                        "중증", "중증(기존1급~3급)",
                        "경증", "경증(기존4급~6급)"
                    )
                )),
                new NoMatch("wrong-name"),
                new NoMatch("wrong-control")
            );
    }

    @Test
    void mapsUniversityScaleAndAdditionalMajorsThroughTheActualSeed() {
        var resolution = resolve("educationuniversity", List.of(
            field("scale", "rcdPerf_2", null, FormControl.BUTTON),
            field("double", "dblMajorNm_2", "dblMajorNm", FormControl.TEXT),
            field("minor", "minorNm_2", "minorNm", FormControl.TEXT)
        ));

        assertThat(resolution.results()).containsExactly(
            Match.of("scale", new ButtonOptionBinding(
                "education.university.gpaScale",
                Map.of("4.00", "4.0", "4.30", "4.3", "4.50", "4.5", "100.00", "100"),
                Map.of("4.0", "4", "4.3", "4.3", "4.5", "4.5", "100", "100")
            )),
            Match.of("double", new DirectBinding(
                "education.university.additionalMajorName"
            )),
            Match.of("minor", new DirectBinding(
                "education.university.minorName"
            ))
        );
    }

    @Test
    void doesNotReuseUniversityBindingsInOtherRowsOrUnverifiedControls() {
        for (var group : List.of("educationhighschool", "educationgraduateschool", "career")) {
            assertThat(resolve(group, List.of(
                field("scale", "rcdPerf_2", null, FormControl.BUTTON),
                field("double", "dblMajorNm_2", "dblMajorNm", FormControl.TEXT),
                field("minor", "minorNm_2", "minorNm", FormControl.TEXT)
            )).results()).containsExactly(
                new NoMatch("scale"),
                new NoMatch("double"),
                new NoMatch("minor")
            );
        }
        assertThat(resolve("educationuniversity", List.of(
            field("wrong-name", "dblMajorNm_2", "majorNm", FormControl.TEXT),
            field("wrong-control", "rcdPerf_2", null, FormControl.TEXT)
        )).results()).containsExactly(
            new NoMatch("wrong-name"),
            new NoMatch("wrong-control")
        );
    }

    private FieldMappingResolver.Resolution resolve(String group, List<FieldCandidate> fields) {
        return new StoredPolicyFieldMappingResolver(policy("hyundai")).resolve(new FieldsAnalysisRequest(
            2, "regression", new FieldsAnalysisRequest.Site("talent.hyundai.com", "/apply/applyWrite.hc"),
            List.of(new FieldsAnalysisRequest.Section("section-root", null, null, List.of(),
                List.of(new FieldsAnalysisRequest.Item("row-2", fields, group))))
        ));
    }

    private FieldCandidate field(String id, String domId, String name, FormControl control) {
        return new FieldCandidate(id, FormElement.INPUT, control, Visibility.VISIBLE,
            null, domId, name, null, null, null, null, null);
    }

    private FieldCandidate selectField(String id, String domId, String name) {
        return new FieldCandidate(id, FormElement.SELECT, FormControl.SELECT, Visibility.VISIBLE,
            null, domId, name, null, null, null, null, null);
    }

    private FormAnalysisPolicyDocument seed(String company) {
        var policies = mock(FormAnalysisPolicyMongoRepository.class);
        var captured = ArgumentCaptor.forClass(FormAnalysisPolicyDocument.class);
        new LocalCompanyFormPolicySeeder(mock(FormAnalysisCompanyMongoRepository.class), policies).run(null);
        verify(policies, times(2)).insert(captured.capture());
        return captured.getAllValues().stream().filter(value -> value.companyKey().equals(company))
            .findFirst().orElseThrow();
    }

    private CompanyFormPolicy policy(String company) {
        var seed = seed(company);
        return CompanyFormPolicy.create(seed.companyKey(), seed.version(),
            seed.preparationFingerprint(), seed.fieldsFingerprint(), seed.actionRules(),
            seed.fieldRules(), new ProfileFields()::contains);
    }
}
