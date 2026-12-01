package com.careerform.formanalysis.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.careerform.formanalysis.application.mapper.FieldAnalysisAssembler;
import com.careerform.formanalysis.application.port.FieldMappingResolver;
import com.careerform.formanalysis.application.port.FieldMappingResolver.DirectBinding;
import com.careerform.formanalysis.application.port.FieldMappingResolver.DerivedBinding;
import com.careerform.formanalysis.application.port.FieldMappingResolver.DerivedRecipe;
import com.careerform.formanalysis.application.routing.TestRouters;
import com.careerform.formanalysis.domain.FieldInteractionPolicy;
import com.careerform.formanalysis.domain.SupportedProfileFields;
import com.careerform.formanalysis.api.dto.request.FieldsAnalysisRequest;
import com.careerform.formanalysis.api.dto.request.FieldsAnalysisRequest.FieldCandidate;
import com.careerform.formanalysis.api.dto.request.FieldsAnalysisRequest.FormControl;
import com.careerform.formanalysis.api.dto.request.FieldsAnalysisRequest.FormElement;
import com.careerform.formanalysis.api.dto.request.FieldsAnalysisRequest.Item;
import com.careerform.formanalysis.api.dto.request.FieldsAnalysisRequest.Option;
import com.careerform.formanalysis.api.dto.request.FieldsAnalysisRequest.Section;
import com.careerform.formanalysis.api.dto.request.FieldsAnalysisRequest.Site;
import com.careerform.formanalysis.api.dto.request.FieldsAnalysisRequest.Visibility;
import com.careerform.formanalysis.api.dto.response.FieldsAnalysisResponse;
import com.careerform.formanalysis.api.dto.response.FieldsAnalysisResponse.AnalysisStatus;
import com.careerform.formanalysis.api.dto.response.FieldsAnalysisResponse.AutofillPolicy;
import com.careerform.formanalysis.api.dto.response.FieldsAnalysisResponse.InteractionStatus;
import com.careerform.formanalysis.api.dto.response.FieldsAnalysisResponse.MappingStatus;
import com.careerform.formanalysis.api.dto.response.FieldsAnalysisResponse.MatchType;
import com.careerform.formanalysis.api.dto.response.FieldsAnalysisResponse.MatchedFieldAnalysis;
import com.careerform.formanalysis.api.dto.response.FieldsAnalysisResponse.Mode;
import com.careerform.formanalysis.api.dto.response.FieldsAnalysisResponse.NoMatchFieldAnalysis;
import com.careerform.formanalysis.api.dto.response.FieldsAnalysisResponse.ReasonCode;
import com.careerform.formanalysis.api.dto.response.FieldsAnalysisResponse.WarningCode;
import com.careerform.formanalysis.api.dto.response.FieldsAnalysisResponse.WriteCommand;
import com.careerform.formanalysis.api.dto.response.FieldsAnalysisResponse.WritePlan;
import com.careerform.formanalysis.exception.InvalidSnapshotException;
import com.careerform.formanalysis.exception.ResolverException;
import com.careerform.formanalysis.config.AnalysisProviderSelection;

import tools.jackson.databind.ObjectMapper;

@DisplayName("필드 분석 서비스")
class FieldsAnalysisServiceTest {

    @ParameterizedTest
    @ValueSource(strings = {
        "education.university.schoolName", "education.university.schoolRegion",
        "education.university.majorName", "education.highSchool.schoolName",
        "education.graduateSchool.schoolName"
    })
    void returnsGenericSearchPlanForCanonicalReadonlyText(String key) {
        FieldsAnalysisResponse response = searchResponse(key);

        assertThat(response.mode()).isEqualTo(Mode.GENERIC);
        assertThat(response.analysisStatus()).isEqualTo(AnalysisStatus.COMPLETE);
        assertThat(response.fields()).containsExactly(new MatchedFieldAnalysis(
            "search-field", MatchType.MATCH, new DirectBinding(key),
            AutofillPolicy.CONDITIONAL, MappingStatus.LLM_SUGGESTED,
            InteractionStatus.READY, new WritePlan(WriteCommand.SEARCH_SELECTION)
        ));
    }

    @Test
    void advertisesSelectDateOnlyForReadonlyDateDirectFields() {
        FieldCandidate candidate = new FieldCandidate(
            "date-field", FormElement.INPUT, FormControl.TEXT, Visibility.VISIBLE,
            "입사일", null, null, null, null, true, null, null,
            new FieldsAnalysisRequest.SemanticContext(
                null, FieldsAnalysisRequest.InputType.TEXT, null, null, null, null, null, null
            )
        );
        FieldsAnalysisRequest request = new FieldsAnalysisRequest(
            2, "date-snapshot", site(),
            List.of(new Section("section-1", null, null, List.of(candidate), null)),
            List.of(WriteCommand.SELECT_DATE)
        );
        FieldMappingResolver resolver = resolver(ignored -> new FieldMappingResolver.Resolution(
            2, "date-snapshot", List.of(new FieldMappingResolver.Match(
                "date-field", "education.university.startDate"
            ))
        ));

        FieldsAnalysisResponse response = service(Optional.of(resolver)).analyze(request);

        assertThat(response.fields()).containsExactly(new MatchedFieldAnalysis(
            "date-field", MatchType.MATCH, new DirectBinding("education.university.startDate"),
            AutofillPolicy.ALLOWED, MappingStatus.LLM_SUGGESTED,
            InteractionStatus.READY, new WritePlan(WriteCommand.SELECT_DATE)
        ));
    }

    @Test
    void omittedCapabilityKeepsReadonlyDateBlocked() {
        FieldCandidate candidate = new FieldCandidate(
            "date-field", FormElement.INPUT, FormControl.TEXT, Visibility.VISIBLE,
            "입사일", null, null, null, null, true, null, null,
            new FieldsAnalysisRequest.SemanticContext(
                null, FieldsAnalysisRequest.InputType.DATE, null, null, null, null, null, null
            )
        );
        FieldsAnalysisRequest request = new FieldsAnalysisRequest(
            2, "date-snapshot", site(),
            List.of(new Section("section-1", null, null, List.of(candidate), null))
        );
        FieldMappingResolver resolver = resolver(ignored -> new FieldMappingResolver.Resolution(
            2, "date-snapshot", List.of(new FieldMappingResolver.Match(
                "date-field", "education.university.schoolName"
            ))
        ));

        assertThat(service(Optional.of(resolver)).analyze(request).fields().getFirst())
            .extracting(FieldsAnalysisResponse.FieldAnalysis::candidateId)
            .isEqualTo("date-field");
        assertThat(((MatchedFieldAnalysis) service(Optional.of(resolver)).analyze(request).fields().getFirst())
            .writePlan()).isNull();
    }

    @Test
    void invalidCanonicalSearchBindingFailsClosedBeforeCreatingPlan() {
        assertUnavailable(searchResponse("education.university.schoolLocation"));
    }

    private static FieldsAnalysisResponse searchResponse(String key) {
        FieldCandidate candidate = new FieldCandidate(
            "search-field", FormElement.INPUT, FormControl.TEXT, Visibility.VISIBLE,
            "합성 검색 필드", null, null, null, null, true, null, null,
            new FieldsAnalysisRequest.SemanticContext(
                null, FieldsAnalysisRequest.InputType.TEXT, null, null, null, null, null, null
            )
        );
        FieldsAnalysisRequest request = new FieldsAnalysisRequest(
            2, "search-snapshot", site(),
            List.of(new Section("section-1", null, null, List.of(candidate), null))
        );
        FieldMappingResolver resolver = resolver(ignored -> new FieldMappingResolver.Resolution(
            2, "search-snapshot", List.of(new FieldMappingResolver.Match("search-field", key))
        ));
        return service(Optional.of(resolver)).analyze(request);
    }

    @Test
    @DisplayName("Resolver가 없으면 후보가 없어도 PARTIAL 응답을 반환한다")
    void reportsUnavailableWhenResolverIsAbsentEvenWithoutCandidates() {
        FieldsAnalysisResponse response = service(Optional.empty()).analyze(emptyRequest());

        assertUnavailable(response);
    }

    @Test
    @DisplayName("후보가 없으면 사용 가능한 Resolver를 호출하지 않는다")
    void doesNotCallAvailableResolverWhenThereAreNoCandidates() {
        AtomicInteger calls = new AtomicInteger();
        FieldMappingResolver resolver = resolver(request -> {
            calls.incrementAndGet();
            throw new AssertionError("후보가 없으면 Resolver를 호출하면 안 됩니다");
        });

        FieldsAnalysisResponse response = service(Optional.of(resolver))
            .analyze(emptyRequest());

        assertThat(calls).hasValue(0);
        assertThat(response.analysisStatus()).isEqualTo(AnalysisStatus.COMPLETE);
        assertThat(response.fields()).isEmpty();
        assertThat(response.warningCodes()).isNull();
    }

    @Test
    @DisplayName("Resolver 순서와 무관하게 모든 필드를 요청 순서로 반환한다")
    void mapsEveryFieldInRequestTraversalOrder() {
        FieldMappingResolver resolver = resolver(
            ignored -> new FieldMappingResolver.Resolution(
                2,
                "snapshot-1",
                List.of(
                    new FieldMappingResolver.NoMatch("field-item"),
                    new FieldMappingResolver.Match(
                        "field-direct",
                        "contact.contact.email"
                    )
                )
            )
        );

        FieldsAnalysisResponse response = service(Optional.of(resolver)).analyze(request());

        assertThat(response.analysisStatus()).isEqualTo(AnalysisStatus.COMPLETE);
        assertThat(response.fields()).containsExactly(
            new MatchedFieldAnalysis(
                "field-direct",
                MatchType.MATCH,
                "contact.contact.email",
                AutofillPolicy.ALLOWED,
                MappingStatus.LLM_SUGGESTED,
                InteractionStatus.READY,
                new WritePlan(WriteCommand.SET_TEXT)
            ),
            new NoMatchFieldAnalysis(
                "field-item",
                MatchType.NO_MATCH,
                MappingStatus.LLM_SUGGESTED,
                InteractionStatus.BLOCKED,
                List.of(ReasonCode.NO_MATCH)
            )
        );
    }

    @Test
    @DisplayName("조합 binding은 실제 값을 보내지 않고 성명 recipe를 반환한다")
    void returnsDerivedBindingForFullNameField() {
        FieldMappingResolver resolver = resolver(
            ignored -> new FieldMappingResolver.Resolution(
                2,
                "snapshot-1",
                List.of(
                    new FieldMappingResolver.Match(
                        "field-direct",
                        new FieldMappingResolver.DirectBinding("contact.contact.email")
                    ),
                    new FieldMappingResolver.Match(
                        "field-item",
                        new FieldMappingResolver.DerivedBinding(
                            FieldMappingResolver.DerivedRecipe.KOREAN_FULL_NAME
                        )
                    )
                )
            )
        );

        FieldsAnalysisResponse response = service(Optional.of(resolver)).analyze(request());

        assertThat(response.fields().getFirst()).isEqualTo(
            new MatchedFieldAnalysis(
                "field-direct",
                MatchType.MATCH,
                new DirectBinding("contact.contact.email"),
                AutofillPolicy.ALLOWED,
                MappingStatus.LLM_SUGGESTED,
                InteractionStatus.READY,
                new WritePlan(WriteCommand.SET_TEXT)
            )
        );
        assertThat(response.fields().get(1)).isEqualTo(
            new MatchedFieldAnalysis(
                "field-item",
                MatchType.MATCH,
                new DerivedBinding(DerivedRecipe.KOREAN_FULL_NAME),
                AutofillPolicy.ALLOWED,
                MappingStatus.LLM_SUGGESTED,
                InteractionStatus.READY,
                new WritePlan(WriteCommand.SET_TEXT)
            )
        );
    }

    @Test
    @DisplayName("병역·보훈·장애 매핑의 일반 자동 기입 정책을 응답으로 전파한다")
    void propagatesAllowedPolicyForMilitaryVeteranAndDisabilityBindings() {
        FieldsAnalysisRequest sensitiveRequest = new FieldsAnalysisRequest(
            2,
            "sensitive-snapshot",
            site(),
            List.of(new Section("section-1", null, null, List.of(
                field("military"), field("veteran"), field("disability")
            ), null))
        );
        FieldMappingResolver resolver = resolver(ignored -> new FieldMappingResolver.Resolution(
            2,
            "sensitive-snapshot",
            List.of(
                new FieldMappingResolver.Match("military", "military.military.militaryStatus"),
                new FieldMappingResolver.Match("veteran", "veteran.veteran.veteranStatus"),
                new FieldMappingResolver.Match("disability", "disability.disability.disabilityRegistrationNumber")
            )
        ));

        FieldsAnalysisResponse response = service(Optional.of(resolver)).analyze(sensitiveRequest);

        assertThat(response.fields())
            .allSatisfy(field -> assertThat(((MatchedFieldAnalysis) field).autofillPolicy())
                .isEqualTo(AutofillPolicy.ALLOWED));
    }

    @Test
    @DisplayName("모든 판단이 NO_MATCH여도 필드별 COMPLETE 결과를 반환한다")
    void treatsAllNoMatchAsCompleteExplicitFieldResults() {
        FieldMappingResolver resolver = resolver(ignored -> validNoMatchResolution());

        FieldsAnalysisResponse response = service(Optional.of(resolver)).analyze(request());

        assertThat(response.analysisStatus()).isEqualTo(AnalysisStatus.COMPLETE);
        assertThat(response.fields()).hasSize(2)
            .allMatch(NoMatchFieldAnalysis.class::isInstance);
        assertThat(response.warningCodes()).isNull();
    }

    @Test
    @DisplayName("Resolver 장애가 발생하면 결과 전체를 버리고 PARTIAL로 반환한다")
    void discardsAllResultsWhenResolverIsUnavailable() {
        FieldMappingResolver resolver = resolver(ignored -> {
            throw new ResolverException("private-provider-marker");
        });

        FieldsAnalysisResponse response = service(Optional.of(resolver)).analyze(request());

        assertUnavailable(response);
    }

    @ParameterizedTest
    @MethodSource("invalidResolverOutputs")
    @DisplayName("Resolver 출력 계약이 어긋나면 결과 전체를 폐기한다")
    void discardsEveryResultWhenResolverOutputViolatesTheContract(
        FieldMappingResolver.Resolution invalidOutput
    ) {
        FieldMappingResolver resolver = resolver(ignored -> invalidOutput);

        FieldsAnalysisResponse response = service(Optional.of(resolver)).analyze(request());

        assertUnavailable(response);
    }

    @Test
    @DisplayName("애플리케이션 버그는 LLM 장애로 숨기지 않는다")
    void doesNotConvertUnexpectedApplicationBugToLlmUnavailable() {
        FieldMappingResolver resolver = resolver(ignored -> {
            throw new IllegalStateException("synthetic-local-bug");
        });

        assertThatThrownBy(() -> service(Optional.of(resolver)).analyze(request()))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("synthetic-local-bug");
    }

    @Test
    @DisplayName("fields 성공 응답을 외부 JSON 계약 그대로 직렬화한다")
    void serializesFieldsWithOnlyTheExternalContractProperties() {
        FieldsAnalysisResponse response = FieldsAnalysisResponse.complete(
            "snapshot-1",
            List.of(
                new MatchedFieldAnalysis(
                    "field-1",
                    MatchType.MATCH,
                    "contact.contact.email",
                    AutofillPolicy.ALLOWED,
                    MappingStatus.LLM_SUGGESTED,
                    InteractionStatus.READY,
                    new WritePlan(WriteCommand.SET_TEXT)
                ),
                new NoMatchFieldAnalysis(
                    "field-2",
                    MatchType.NO_MATCH,
                    MappingStatus.LLM_SUGGESTED,
                    InteractionStatus.BLOCKED,
                    List.of(ReasonCode.NO_MATCH)
                )
            )
        );

        assertThat(new ObjectMapper().writeValueAsString(response)).isEqualTo(
            "{\"snapshotId\":\"snapshot-1\",\"mode\":\"GENERIC\","
                + "\"analysisStatus\":\"COMPLETE\",\"fields\":[{"
                + "\"candidateId\":\"field-1\",\"matchType\":\"MATCH\","
                + "\"valueBinding\":{\"type\":\"DIRECT\","
                + "\"profileFieldKey\":\"contact.contact.email\"},"
                + "\"autofillPolicy\":\"ALLOWED\","
                + "\"mappingStatus\":\"LLM_SUGGESTED\","
                + "\"interactionStatus\":\"READY\","
                + "\"writePlan\":{\"command\":\"SET_TEXT\"}},{"
                + "\"candidateId\":\"field-2\",\"matchType\":\"NO_MATCH\","
                + "\"mappingStatus\":\"LLM_SUGGESTED\","
                + "\"interactionStatus\":\"BLOCKED\","
                + "\"reasonCodes\":[\"NO_MATCH\"]}]}"
        );
    }

    @Test
    @DisplayName("필드 응답의 예약 enum wire 값을 유지한다")
    void retainsReservedResponseEnumValues() {
        assertThat(Mode.values()).containsExactly(Mode.ADAPTER, Mode.GENERIC);
        assertThat(WarningCode.values()).containsExactly(
            WarningCode.UNRESOLVED_FIELD,
            WarningCode.LLM_UNAVAILABLE
        );
    }

    @Test
    @DisplayName("필드 snapshot의 candidate ID 중복을 거부한다")
    void rejectsDuplicateCandidateIds() {
        FieldsAnalysisRequest duplicate = new FieldsAnalysisRequest(
            2,
            "snapshot-1",
            site(),
            List.of(new Section(
                "section-fields",
                null,
                null,
                List.of(field("same-field")),
                List.of(new Item("item-1", List.of(field("same-field"))))
            ))
        );

        assertThatThrownBy(() -> service(Optional.empty()).analyze(duplicate))
            .isInstanceOf(InvalidSnapshotException.class);
    }

    @Test
    @DisplayName("필드 snapshot의 section ID 중복은 프론트가 정제한 순서를 신뢰한다")
    void acceptsDuplicateSectionIds() {
        FieldsAnalysisRequest duplicateSections = new FieldsAnalysisRequest(
            2,
            "snapshot-1",
            site(),
            List.of(
                section("same-section", null),
                section("same-section", null)
            )
        );

        FieldsAnalysisResponse response = service(Optional.of(
            resolver(ignored -> new FieldMappingResolver.Resolution(
                2,
                "snapshot-1",
                List.of()
            ))
        )).analyze(duplicateSections);

        assertThat(response.analysisStatus()).isEqualTo(AnalysisStatus.COMPLETE);
    }

    @Test
    @DisplayName("parent 관계와 item·option ID 중복은 프론트가 정제한 snapshot을 신뢰한다")
    void acceptsParentRelationshipsAndDuplicateItemAndOptionIds() {
        FieldCandidate field = new FieldCandidate(
            "field-1",
            FormElement.SELECT,
            FormControl.SELECT,
            Visibility.VISIBLE,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            List.of(
                new Option("same-option", "첫 번째"),
                new Option("same-option", "두 번째")
            )
        );
        FieldsAnalysisRequest relaxed = new FieldsAnalysisRequest(
            2,
            "snapshot-1",
            site(),
            List.of(
                new Section(
                    "missing-parent",
                    "unknown-section",
                    null,
                    List.of(field),
                    List.of(
                        new Item("same-item", List.of(field("field-2"))),
                        new Item("same-item", List.of(field("field-3")))
                    )
                ),
                section("self-parent", "self-parent"),
                section("cycle-a", "cycle-b"),
                section("cycle-b", "cycle-a")
            )
        );
        FieldMappingResolver resolver = resolver(
            ignored -> new FieldMappingResolver.Resolution(
                2,
                "snapshot-1",
                List.of(
                    new FieldMappingResolver.NoMatch("field-1"),
                    new FieldMappingResolver.NoMatch("field-2"),
                    new FieldMappingResolver.NoMatch("field-3")
                )
            )
        );

        FieldsAnalysisResponse response = service(Optional.of(resolver)).analyze(relaxed);

        assertThat(response.analysisStatus()).isEqualTo(AnalysisStatus.COMPLETE);
    }

    private static FieldsAnalysisService service(
        Optional<FieldMappingResolver> resolver
    ) {
        return new FieldsAnalysisService(
            resolver,
            TestRouters.router((host, path) ->
                new com.careerform.formanalysis.application.port.policy
                    .CompanyFormPolicyProvider.NotRegistered()),
            new FieldAnalysisAssembler(new FieldInteractionPolicy(),
                new SupportedProfileFields()),
            new SupportedProfileFields(),
            AnalysisProviderSelection.alwaysEnabled(),
            (siteHost, sitePath) -> null
        );
    }

    private static FieldMappingResolver resolver(
        Function<FieldsAnalysisRequest, FieldMappingResolver.Resolution> behavior
    ) {
        return new FieldMappingResolver() {
            @Override
            public Resolution resolve(FieldsAnalysisRequest request) {
                return behavior.apply(request);
            }
        };
    }

    private static Stream<FieldMappingResolver.Resolution> invalidResolverOutputs() {
        List<FieldMappingResolver.Result> valid = List.of(
            new FieldMappingResolver.NoMatch("field-direct"),
            new FieldMappingResolver.NoMatch("field-item")
        );
        return Stream.of(
            null,
            new FieldMappingResolver.Resolution(1, "snapshot-1", valid),
            new FieldMappingResolver.Resolution(2, "another-snapshot", valid),
            new FieldMappingResolver.Resolution(2, "snapshot-1", null),
            new FieldMappingResolver.Resolution(2, "snapshot-1", List.of(
                new FieldMappingResolver.NoMatch("field-direct")
            )),
            new FieldMappingResolver.Resolution(2, "snapshot-1", List.of(
                new FieldMappingResolver.NoMatch("field-direct"),
                new FieldMappingResolver.NoMatch("field-direct")
            )),
            new FieldMappingResolver.Resolution(2, "snapshot-1", List.of(
                new FieldMappingResolver.NoMatch("field-direct"),
                new FieldMappingResolver.NoMatch("unknown-field")
            )),
            new FieldMappingResolver.Resolution(2, "snapshot-1", List.of(
                new FieldMappingResolver.Match("field-direct", "contact.email"),
                new FieldMappingResolver.NoMatch("field-item")
            )),
            new FieldMappingResolver.Resolution(2, "snapshot-1", List.of(
                new FieldMappingResolver.Match(
                    "field-direct",
                    "languages.languageTest.evidenceDocumentPath"
                ),
                new FieldMappingResolver.NoMatch("field-item")
            ))
        );
    }

    private static void assertUnavailable(FieldsAnalysisResponse response) {
        assertThat(response.mode()).isEqualTo(Mode.GENERIC);
        assertThat(response.analysisStatus()).isEqualTo(AnalysisStatus.PARTIAL);
        assertThat(response.warningCodes()).containsExactly(WarningCode.LLM_UNAVAILABLE);
        assertThat(response.fields()).isEmpty();
    }

    private static FieldMappingResolver.Resolution validNoMatchResolution() {
        return new FieldMappingResolver.Resolution(
            2,
            "snapshot-1",
            List.of(
                new FieldMappingResolver.NoMatch("field-item"),
                new FieldMappingResolver.NoMatch("field-direct")
            )
        );
    }

    private static FieldsAnalysisRequest emptyRequest() {
        return new FieldsAnalysisRequest(
            2,
            "snapshot-1",
            site(),
            List.of(section("section-1", null))
        );
    }

    private static FieldsAnalysisRequest request() {
        return new FieldsAnalysisRequest(
            2,
            "snapshot-1",
            site(),
            List.of(new Section(
                "section-1",
                null,
                "기본 정보",
                List.of(field("field-direct")),
                List.of(new Item("item-1", List.of(field("field-item"))))
            ))
        );
    }

    private static Section section(String sectionId, String parentSectionId) {
        return new Section(
            sectionId,
            parentSectionId,
            null,
            List.of(),
            null
        );
    }

    private static FieldCandidate field(String candidateId) {
        return new FieldCandidate(
            candidateId,
            FormElement.INPUT,
            FormControl.TEXT,
            Visibility.VISIBLE,
            "합성 필드",
            null,
            null,
            null,
            null,
            null,
            null,
            null
        );
    }

    private static Site site() {
        return new Site("example.test", "/application/*");
    }
}
