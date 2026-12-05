package com.careerform.formanalysis.policy.infrastructure.mongo;

import static org.assertj.core.api.Assertions.assertThat;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import com.careerform.formanalysis.common.domain.match.Match;
import com.careerform.formanalysis.common.domain.match.NoMatch;
import com.careerform.formanalysis.common.domain.match.Result;
import com.careerform.formanalysis.common.domain.binding.DerivedBinding;
import com.careerform.formanalysis.common.domain.binding.DerivedRecipe;
import com.careerform.formanalysis.common.domain.binding.LookupBinding;
import com.careerform.formanalysis.common.domain.decision.InteractionStatus;
import com.careerform.formanalysis.adapter.field.api.dto.response.FieldsAnalysisResponse.MatchedFieldAnalysis;
import com.careerform.formanalysis.common.domain.decision.WriteCommand;
import com.careerform.formanalysis.adapter.field.application.mapper.FieldsAnalysisMapper;
import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy;
import com.careerform.formanalysis.adapter.field.application.resolver.GreetingFieldMappingResolver;
import com.careerform.formanalysis.adapter.field.application.resolver.FieldMappingResolver.*;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest;
import com.careerform.formanalysis.policy.infrastructure.mongo.factory.GreetingCompanyFormPolicyFactory;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.*;

class GreetingExpandedMappingTest {
    @Test
    void mapsBasicFieldsButNotCompanyQuestions() {
        assertThat(resolve(List.of(field("birth", "basicInformation.birthdate", FormControl.BUTTON, null),
            field("email", "basicInformation.email", FormControl.TEXT, null),
            field("question", "applicationDetail.availableStart.date", FormControl.BUTTON, null)), null))
            .containsExactly(Match.of("birth", "personal.personal.birthDate"),
                Match.of("email", "contact.contact.email"), new NoMatch("question"));
    }

    @Test
    void mapsOnlyExactGreetingNationalityComboboxToSearchSelection() {
        var nationality = field("nationality", "basicInformation.nationalityCode", FormControl.TEXT, null);
        var mappings = resolve(List.of(nationality,
            field("custom", "applicationDetail.nationalityCode", FormControl.TEXT, null)), null);

        assertThat(mappings).containsExactly(Match.of("nationality", "personal.personal.nationality"),
            new NoMatch("custom"));
        assertThat(resolve(List.of(field("wrong-control", "basicInformation.nationalityCode",
            FormControl.BUTTON, null)), null)).containsExactly(new NoMatch("wrong-control"));
        assertThat(new com.careerform.formanalysis.common.domain.FieldInteractionPolicy()
            .evaluateGreeting(nationality, mappings.getFirst(), List.of()).writeCommand())
            .isEqualTo(WriteCommand.SEARCH_SELECTION);
    }

    @Test
    void mapsOnlyUniqueGreetingEnglishFullNameGivenFirst() {
        var policy = new com.careerform.formanalysis.common.domain.FieldInteractionPolicy();
        var englishName = field("english", "basicInformation.englishName", FormControl.TEXT, null);
        var ordinaryQuestion = field("question", "applicationDetail.englishName", FormControl.TEXT, null);
        var wrongControl = field("button", "basicInformation.englishName", FormControl.BUTTON, null);
        var mappings = resolve(List.of(englishName, ordinaryQuestion), null);

        assertThat(mappings).containsExactly(Match.of("english", new DerivedBinding(DerivedRecipe.ENGLISH_FULL_NAME_GIVEN_FIRST), false), new NoMatch("question"));
        var englishDecision = policy.evaluateGreeting(englishName, mappings.getFirst(), List.of());
        assertThat(englishDecision.interactionStatus()).isEqualTo(InteractionStatus.READY);
        assertThat(englishDecision.reasonCodes()).isEmpty();
        assertThat(englishDecision.writeCommand()).isEqualTo(WriteCommand.SET_TEXT);
        assertThat(policy.evaluateGreeting(ordinaryQuestion, mappings.get(1), List.of()).interactionStatus())
            .isEqualTo(InteractionStatus.BLOCKED);
        assertThat(policy.evaluateGreeting(wrongControl, resolve(List.of(wrongControl), null).getFirst(), List.of()).interactionStatus())
            .isEqualTo(InteractionStatus.BLOCKED);

        assertThat(resolve(List.of(englishName, wrongControl), null))
            .containsExactly(new NoMatch("english"), new NoMatch("button"));
        var duplicates = resolve(List.of(englishName,
            field("english-copy", "basicInformation.englishName", FormControl.TEXT, null)), null);
        assertThat(policy.evaluateGreeting(englishName, duplicates.getFirst(), List.of()).interactionStatus())
            .isEqualTo(InteractionStatus.BLOCKED);
    }

    @Test
    void rejectsEveryCandidateWithAnAmbiguousGreetingName() {
        var repeat = new RepeatContext("educationuniversity", 0, 1);
        assertThat(resolve(List.of(
            field("email-first", "basicInformation.email", FormControl.TEXT, null),
            field("email-second", "basicInformation.email", FormControl.TEXT, null)), List.of(
            new Item("u0", List.of(
                field("school-first", "educationalBackground.universities.0.schoolName", FormControl.TEXT, repeat),
                field("school-second", "educationalBackground.universities.0.schoolName", FormControl.TEXT, repeat)
            ), "educationuniversity"))))
            .containsExactly(new NoMatch("email-first"), new NoMatch("email-second"),
                new NoMatch("school-first"), new NoMatch("school-second"));
    }

    @Test
    void mapsOnlyExactEducationGroupAndRow() {
        var uni = new RepeatContext("educationuniversity", 1, 2);
        var grad = new RepeatContext("educationgraduateschool", 0, 1);
        assertThat(resolve(List.of(), List.of(
            new Item("u1", List.of(field("school", "educationalBackground.universities.1.schoolName", FormControl.TEXT, uni)), "educationuniversity"),
            new Item("g0", List.of(field("gpa", "educationalBackground.graduateSchools.0.gpa.score", FormControl.TEXT, grad)), "educationgraduateschool"),
            new Item("wrong", List.of(field("cross", "educationalBackground.universities.1.schoolName", FormControl.TEXT, uni)), "educationgraduateschool"),
            new Item("bad-row", List.of(field("row", "educationalBackground.universities.0.schoolName", FormControl.TEXT, uni)), "educationuniversity"),
            new Item("unknown", List.of(field("missing", "educationalBackground.universities.0.schoolName", FormControl.TEXT, null)), "educationuniversity")
        ))).containsExactly(Match.of("school", "education.university.schoolName"),
            Match.of("gpa", "education.graduateSchool.gpaScore"), new NoMatch("cross"), new NoMatch("row"), new NoMatch("missing"));
    }

    @Test
    void translatesOnlyExplicitUniversityTransferStatusLabels() {
        var repeat = new RepeatContext("educationuniversity", 0, 1);
        assertThat(resolve(List.of(), List.of(new Item("u0", List.of(
            field("admission", "educationalBackground.universities.0.admissionType", FormControl.RADIO, repeat)),
            "educationuniversity")))).containsExactly(Match.of("admission", new LookupBinding(
                "education.university.transferStatus", java.util.Map.of("비해당", "입학", "해당", "편입"))));
    }

    @Test
    void translatesOnlyTheFourVerifiedUniversityGpaScales() {
        var repeat = new RepeatContext("educationuniversity", 0, 1);
        assertThat(resolve(List.of(), List.of(new Item("u0", List.of(
            field("scale", "educationalBackground.universities.0.gpa.scoreScale", FormControl.BUTTON, repeat)),
            "educationuniversity")))).containsExactly(Match.of("scale", new LookupBinding(
                "education.university.gpaScale", java.util.Map.of(
                    "4.00", "4.0", "4.30", "4.3", "4.50", "4.5", "100.00", "100"))));
    }

    @Test
    void translatesGraduateGpaScalesAndPreservesOnlyVerifiedExactLabels() {
        var repeat = new RepeatContext("educationgraduateschool", 0, 1);
        assertThat(resolve(List.of(), List.of(new Item("g0", List.of(
            field("scale", "educationalBackground.graduateSchools.0.gpa.scoreScale", FormControl.BUTTON, repeat)),
            "educationgraduateschool")))).containsExactly(Match.of("scale", new LookupBinding(
                "education.graduateSchool.gpaScale", java.util.Map.ofEntries(
                    java.util.Map.entry("4.00", "4.0"), java.util.Map.entry("4.30", "4.3"),
                    java.util.Map.entry("4.50", "4.5"), java.util.Map.entry("100.00", "100"),
                    java.util.Map.entry("3.0", "3.0"), java.util.Map.entry("3.5", "3.5"),
                    java.util.Map.entry("4.0", "4.0"), java.util.Map.entry("4.3", "4.3"),
                    java.util.Map.entry("4.5", "4.5"), java.util.Map.entry("5.0", "5.0"),
                    java.util.Map.entry("7.0", "7.0"), java.util.Map.entry("20", "20"),
                    java.util.Map.entry("100", "100")))));
    }

    @Test
    void mapsVerifiedEducationControlsAndTopLevelStatus() {
        var repeat = new RepeatContext("educationgraduateschool", 0, 1);
        assertThat(resolve(List.of(
            field("military", "militaryServicePreferentialEmploymentStatus.militaryService.militaryServiceStatus", FormControl.BUTTON, null),
            field("disability", "militaryServicePreferentialEmploymentStatus.disability.disabilityStatus", FormControl.RADIO, null),
            field("veteran", "militaryServicePreferentialEmploymentStatus.veteran.veteranStatus", FormControl.RADIO, null)), List.of(
            new Item("g0", List.of(
                field("start", "educationalBackground.graduateSchools.0.enrollmentPeriod.startDate", FormControl.BUTTON, repeat),
                field("degree", "educationalBackground.graduateSchools.0.degreeLevel", FormControl.BUTTON, repeat),
                field("major", "educationalBackground.graduateSchools.0.majors.0", FormControl.TEXT, repeat),
                field("major-field", "educationalBackground.graduateSchools.0.majors.0.majorField", FormControl.BUTTON, repeat)
            ), "educationgraduateschool"))))
            .containsExactly(Match.of("military", "military.military.militaryStatus"),
                Match.of("disability", "disability.disability.disabilityStatus"),
                Match.of("veteran", "veteran.veteran.veteranStatus"),
                Match.of("start", "education.graduateSchool.startDate"),
                Match.of("degree", "education.graduateSchool.degreeLevel"),
                Match.of("major", "education.graduateSchool.majorName"),
                Match.of("major-field", "education.graduateSchool.majorField"));
    }

    @Test
    void rejectsTopLevelIdentityPlacedInsideAnUngroupedItem() {
        assertThat(resolve(List.of(), List.of(new Item("unknown", List.of(
            field("email", "basicInformation.email", FormControl.TEXT, null))))))
            .containsExactly(new NoMatch("email"));
    }

    @Test
    void rejectsWrongControlAndUnverifiedMajor() {
        var repeat = new RepeatContext("educationuniversity", 0, 1);
        assertThat(resolve(List.of(field("top", "educationalBackground.universities.0.schoolName", FormControl.TEXT, repeat)), List.of(
            new Item("u0", List.of(field("control", "educationalBackground.universities.0.schoolName", FormControl.BUTTON, repeat),
                field("major", "educationalBackground.universities.0.majors.4", FormControl.TEXT, repeat),
                field("base", "basicInformation.email", FormControl.TEXT, repeat)), "educationuniversity"))))
            .containsExactly(new NoMatch("top"), new NoMatch("control"), new NoMatch("major"), new NoMatch("base"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"supported", "empty", "omitted", "other-command"})
    void usesCalendarOnlyWhenClientSupportsItAndKeepsGreetingSearch(String capability) {
        var doc = GreetingCompanyFormPolicyFactory.create();
        var policy = CompanyFormPolicy.create(doc.companyKey(), doc.version(), doc.preparationFingerprint(),
            doc.fieldsFingerprint(), doc.actionRules(), doc.fieldRules(), new ProfileFields()::contains);
        var router = com.careerform.formanalysis.policy.application.routing.TestRouters.router((host, path) ->
            new com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider.Available(policy));
        var service = new com.careerform.formanalysis.adapter.field.application.service.FieldsAnalysisService(router, new FieldsAnalysisMapper(new com.careerform.formanalysis.common.domain.FieldInteractionPolicy(),
                new ProfileFields()), new ProfileFields(),
            (siteHost, sitePath) -> null);
        var request = new FieldsAnalysisRequest(2, "snapshot", new Site("a.career.greetinghr.com", "/ko/o/*/apply"),
            List.of(new Section("root", null, null, List.of(
                field("name", "basicInformation.name", FormControl.TEXT, null),
                field("phone", "basicInformation.phoneNumber.nationalNumber", FormControl.TEXT, null),
                field("birth", "basicInformation.birthdate", FormControl.BUTTON, null)
            ), List.of(new Item("u0", List.of(field("school", "educationalBackground.universities.0.schoolName",
                FormControl.TEXT, new RepeatContext("educationuniversity", 0, 1))), "educationuniversity")))));
        List<WriteCommand> commands = switch (capability) {
            case "supported" -> List.of(WriteCommand.SELECT_DATE);
            case "omitted" -> null;
            case "other-command" -> List.of(WriteCommand.SEARCH_SELECTION);
            default -> List.of();
        };
        var response = service.analyze(new FieldsAnalysisRequest(request.schemaVersion(), request.snapshotId(),
            request.site(), request.sections(), commands));
        var birth = (MatchedFieldAnalysis) response.fields().stream()
            .filter(result -> result.candidateId().equals("birth")).findFirst().orElseThrow();
        if (capability.equals("supported")) {
            assertThat(birth.interactionStatus()).isEqualTo(InteractionStatus.READY);
            assertThat(birth.writePlan().command()).isEqualTo(WriteCommand.SELECT_DATE);
        } else {
            assertThat(birth.interactionStatus()).isEqualTo(InteractionStatus.UNVERIFIED);
            assertThat(birth.writePlan()).isNull();
        }
        assertThat(response.fields()).filteredOn(result -> result.candidateId().equals("school"))
            .extracting(result -> ((MatchedFieldAnalysis) result).writePlan().command())
            .containsExactly(WriteCommand.SEARCH_SELECTION);
    }

    // Names/options are verified against public deployed Greeting JS; installed DOM remains a separate smoke check.
    @Test
    void mapsConditionalDetailsOnlyByExactNamesAndControls() {
        String prefix = "militaryServicePreferentialEmploymentStatus.";
        assertThat(resolve(List.of(
            field("start", prefix + "militaryService.servicePeriod.startDate", FormControl.BUTTON, null),
            field("end", prefix + "militaryService.servicePeriod.endDate", FormControl.BUTTON, null),
            field("number", prefix + "veteranStatus.veteransRegistrationNumber", FormControl.TEXT, null),
            field("wrong", prefix + "veteran.veteransRegistrationNumber", FormControl.TEXT, null),
            field("control", prefix + "militaryService.branchOfService", FormControl.TEXT, null)), null))
            .containsExactly(Match.of("start", "military.military.serviceStartDate"),
                Match.of("end", "military.military.serviceEndDate"),
                Match.of("number", "veteran.veteran.veteranNumber"), new NoMatch("wrong"), new NoMatch("control"));
    }

    @Test
    void conditionalMenusUseOnlyVerifiedSemanticLabels() {
        String prefix = "militaryServicePreferentialEmploymentStatus.";
        var results = resolve(List.of(
            field("branch", prefix + "militaryService.branchOfService", FormControl.BUTTON, null),
            field("rank", prefix + "militaryService.rank", FormControl.BUTTON, null),
            field("grade", prefix + "disability.degreeOfDisability", FormControl.BUTTON, null),
            field("type", prefix + "disability.descriptionOfDisability", FormControl.BUTTON, null)), null);
        assertThat(results).allMatch(Match.class::isInstance);
        var branch = (LookupBinding) ((Match) results.get(0)).valueBinding();
        assertThat(branch.profileFieldKey()).isEqualTo("military.military.militaryBranch");
        assertThat(branch.optionMap()).containsEntry("해병대", "해병").containsEntry("전투경찰", "전경")
            .containsEntry("해양경찰", "해경").containsEntry("의무경찰", "의경");
        var rank = (LookupBinding) ((Match) results.get(1)).valueBinding();
        assertThat(rank.optionMap()).containsEntry("병장", "병장").doesNotContainKey("unknown-rank");
        var grade = (LookupBinding) ((Match) results.get(2)).valueBinding();
        assertThat(grade.optionMap()).containsEntry("중증", "중증(심한장애)")
            .containsEntry("경증", "경증(심하지 않은 장애)").doesNotContainKeys("1급", "2급", "3급", "4급", "5급", "6급");
        var type = (LookupBinding) ((Match) results.get(3)).valueBinding();
        assertThat(type.optionMap()).containsEntry("지체장애", "지체장애")
            .doesNotContainKey("알 수 없는 장애");
    }

    @Test
    void militaryMonthDatesUseGreetingCalendarCommandAndPreserveVisibilityGuard() {
        var interaction = new com.careerform.formanalysis.common.domain.FieldInteractionPolicy();
        for (String edge : List.of("start", "end")) {
            var candidate = field(edge, "militaryServicePreferentialEmploymentStatus.militaryService.servicePeriod."
                + edge + "Date", FormControl.BUTTON, null);
            var mapping = resolve(List.of(candidate), null).getFirst();
            assertThat(interaction.evaluateGreeting(candidate, mapping, List.of(WriteCommand.SELECT_DATE)).writeCommand())
                .isEqualTo(com.careerform.formanalysis.common.domain.decision.WriteCommand.SELECT_DATE);
            var hidden = new FieldCandidate(edge, FormElement.INPUT, FormControl.BUTTON, Visibility.HIDDEN,
                null, null, candidate.domName(), null, null, null, null, null, null);
            assertThat(interaction.evaluateGreeting(hidden, mapping, List.of(WriteCommand.SELECT_DATE)).interactionStatus())
                .isEqualTo(com.careerform.formanalysis.common.domain.decision.InteractionStatus.MANUAL_REVEAL_REQUIRED);
        }
    }

    @Test
    void mapsOnlyGraduateSecondMajorToExistingAdditionalMajorProfileFields() {
        var repeat = new RepeatContext("educationgraduateschool", 1, 2);
        var major = field("name", "educationalBackground.graduateSchools.1.majors.1", FormControl.TEXT, repeat);
        var results = resolve(List.of(), List.of(new Item("g1", List.of(
            major,
            field("classification", "educationalBackground.graduateSchools.1.majors.1.majorClassification", FormControl.BUTTON, repeat),
            field("field", "educationalBackground.graduateSchools.1.majors.1.majorField", FormControl.BUTTON, repeat),
            field("third", "educationalBackground.graduateSchools.1.majors.2", FormControl.TEXT, repeat),
            field("wrong-row", "educationalBackground.graduateSchools.0.majors.1", FormControl.TEXT, repeat)
        ), "educationgraduateschool"), new Item("u0", List.of(
            field("university", "educationalBackground.universities.0.majors.1", FormControl.TEXT,
                new RepeatContext("educationuniversity", 0, 1))), "educationuniversity")));
        assertThat(results).containsExactly(
            Match.of("name", "education.graduateSchool.additionalMajorName"),
            Match.of("classification", "education.graduateSchool.additionalMajorClassification"),
            Match.of("field", "education.graduateSchool.additionalMajorField"),
            new NoMatch("third"), new NoMatch("wrong-row"), Match.of("university", new DerivedBinding(DerivedRecipe.UNIVERSITY_ADDITIONAL_MAJOR_1_NAME)));
        assertThat(new com.careerform.formanalysis.common.domain.FieldInteractionPolicy()
            .evaluateGreeting(major, results.getFirst(), List.of()).writeCommand())
            .isEqualTo(com.careerform.formanalysis.common.domain.decision.WriteCommand.SEARCH_SELECTION);
    }

    private List<Result> resolve(List<FieldCandidate> fields, List<Item> items) {
        var doc = GreetingCompanyFormPolicyFactory.create();
        var policy = CompanyFormPolicy.create(doc.companyKey(), doc.version(), doc.preparationFingerprint(),
            doc.fieldsFingerprint(), doc.actionRules(), doc.fieldRules(), new ProfileFields()::contains);
        return new GreetingFieldMappingResolver(policy).resolve(new FieldsAnalysisRequest(2, "snapshot",
            new Site("kakaomobility.career.greetinghr.com", "/ko/o/*/apply"),
            List.of(new Section("root", null, null, fields, items)))).results();
    }

    private FieldCandidate field(String id, String name, FormControl control, RepeatContext repeat) {
        return new FieldCandidate(id, FormElement.INPUT, control, Visibility.VISIBLE, null, null, name,
            null, null, null, null, null, repeat == null ? null : new SemanticContext(null, null, null, null,
                null, null, null, repeat));
    }
}
