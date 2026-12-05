package com.careerform.formanalysis.adapter.field.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.careerform.formanalysis.adapter.field.application.service.FieldsAnalysisService;
import com.careerform.formanalysis.adapter.field.application.mapper.FieldsAnalysisMapper;
import com.careerform.formanalysis.policy.application.routing.TestRouters;
import com.careerform.formanalysis.common.domain.FieldInteractionPolicy;
import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.FieldCandidate;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.FormControl;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.FormElement;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.Item;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.Option;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.Section;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.Site;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.Visibility;
import com.careerform.formanalysis.adapter.field.api.dto.response.FieldsAnalysisResponse;
import com.careerform.formanalysis.adapter.field.api.dto.response.FieldsAnalysisResponse.AnalysisStatus;
import com.careerform.formanalysis.common.domain.decision.AutofillPolicy;
import com.careerform.formanalysis.common.domain.decision.InteractionStatus;
import com.careerform.formanalysis.adapter.field.api.dto.response.FieldsAnalysisResponse.MappingStatus;
import com.careerform.formanalysis.adapter.field.api.dto.response.FieldsAnalysisResponse.MatchType;
import com.careerform.formanalysis.adapter.field.api.dto.response.FieldsAnalysisResponse.MatchedFieldAnalysis;
import com.careerform.formanalysis.adapter.field.api.dto.response.FieldsAnalysisResponse.Mode;
import com.careerform.formanalysis.adapter.field.api.dto.response.FieldsAnalysisResponse.NoMatchFieldAnalysis;
import com.careerform.formanalysis.common.domain.decision.ReasonCode;
import com.careerform.formanalysis.adapter.field.api.dto.response.FieldsAnalysisResponse.WarningCode;
import com.careerform.formanalysis.common.domain.decision.WriteCommand;
import com.careerform.formanalysis.adapter.field.api.dto.response.FieldsAnalysisResponse.WritePlan;
import com.careerform.formanalysis.common.exception.InvalidSnapshotException;

import tools.jackson.databind.ObjectMapper;

@DisplayName("필드 분석 서비스")
class FieldsAnalysisServiceTest {

    @Test
    @DisplayName("정책이 없는 화면이면 후보가 없어도 PARTIAL 응답을 반환한다")
    void reportsUnavailableForUnregisteredSiteEvenWithoutCandidates() {
        FieldsAnalysisResponse response = service().analyze(emptyRequest());

        assertUnavailable(response);
    }

    @Test
    @DisplayName("정책이 없는 화면이면 후보가 있어도 AI 없이 PARTIAL 응답을 반환한다")
    void reportsUnavailableForUnregisteredSiteWithCandidates() {
        FieldsAnalysisResponse response = service().analyze(request());

        assertUnavailable(response);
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
                    WritePlan.from(WriteCommand.SET_TEXT)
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

        assertThatThrownBy(() -> service().analyze(duplicate))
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

        FieldsAnalysisResponse response = service().analyze(duplicateSections);

        assertUnavailable(response);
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

        FieldsAnalysisResponse response = service().analyze(relaxed);

        assertUnavailable(response);
    }

    private static FieldsAnalysisService service() {
        return new FieldsAnalysisService(
            TestRouters.router((host, path) ->
                new com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider.NotRegistered()),
            new FieldsAnalysisMapper(new FieldInteractionPolicy(),
                new ProfileFields()),
            new ProfileFields(),
            (siteHost, sitePath) -> null
        );
    }

    private static void assertUnavailable(FieldsAnalysisResponse response) {
        assertThat(response.mode()).isEqualTo(Mode.GENERIC);
        assertThat(response.analysisStatus()).isEqualTo(AnalysisStatus.PARTIAL);
        assertThat(response.warningCodes()).containsExactly(WarningCode.LLM_UNAVAILABLE);
        assertThat(response.fields()).isEmpty();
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
