package com.careerform.formanalysis.adapter.preparation.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.careerform.formanalysis.adapter.preparation.application.service.PreparationAnalysisService;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest.ActionCandidate;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest.FormControl;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest.FormElement;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest.Item;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest.Section;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest.Site;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest.Visibility;
import com.careerform.formanalysis.adapter.preparation.api.dto.response.PreparationAnalysisResponse;
import com.careerform.formanalysis.adapter.preparation.api.dto.response.PreparationAnalysisResponse.AnalysisStatus;
import com.careerform.formanalysis.adapter.preparation.api.dto.response.PreparationAnalysisResponse.Command;
import com.careerform.formanalysis.adapter.preparation.api.dto.response.PreparationAnalysisResponse.ExpectedEffect;
import com.careerform.formanalysis.adapter.preparation.api.dto.response.PreparationAnalysisResponse.Mode;
import com.careerform.formanalysis.adapter.preparation.api.dto.response.PreparationAnalysisResponse.RevealSectionPlan;
import com.careerform.formanalysis.adapter.preparation.api.dto.response.PreparationAnalysisResponse.WarningCode;
import com.careerform.formanalysis.common.exception.InvalidSnapshotException;
import com.careerform.formanalysis.policy.application.routing.TestRouters;

import tools.jackson.databind.ObjectMapper;

@DisplayName("준비 분석 서비스")
class PreparationAnalysisServiceTest {

    @Test
    @DisplayName("정책이 없는 화면이면 후보가 없어도 PARTIAL 응답을 반환한다")
    void reportsUnavailableForUnregisteredSiteEvenWithoutCandidates() {
        PreparationAnalysisResponse response = service().analyze(emptyRequest());

        assertUnavailable(response);
    }

    @Test
    @DisplayName("정책이 없는 화면이면 후보가 있어도 AI 없이 PARTIAL 응답을 반환한다")
    void reportsUnavailableForUnregisteredSiteWithCandidates() {
        PreparationAnalysisResponse response = service().analyze(request());

        assertUnavailable(response);
    }

    @Test
    @DisplayName("preparation 성공 응답을 외부 JSON 계약 그대로 직렬화한다")
    void serializesRevealPlanWithOnlyTheExternalContractProperties() {
        PreparationAnalysisResponse response = PreparationAnalysisResponse.complete(
            "snapshot-1",
            List.of(new RevealSectionPlan(
                "action-1",
                Command.REVEAL_SECTION,
                ExpectedEffect.TARGET_VISIBLE,
                "section-target"
            ))
        );

        assertThat(new ObjectMapper().writeValueAsString(response)).isEqualTo(
            "{\"snapshotId\":\"snapshot-1\",\"mode\":\"GENERIC\","
                + "\"analysisStatus\":\"COMPLETE\",\"preparationPlans\":[{"
                + "\"actionCandidateId\":\"action-1\","
                + "\"command\":\"REVEAL_SECTION\","
                + "\"expectedEffect\":\"TARGET_VISIBLE\","
                + "\"targetSectionId\":\"section-target\"}]}"
        );
    }

    @Test
    @DisplayName("준비 응답의 예약 enum wire 값을 유지한다")
    void retainsReservedResponseEnumValues() {
        assertThat(Mode.values()).containsExactly(Mode.ADAPTER, Mode.GENERIC);
        assertThat(WarningCode.values()).containsExactly(
            WarningCode.MANUAL_REVEAL_REQUIRED,
            WarningCode.LLM_UNAVAILABLE
        );
    }

    @Test
    @DisplayName("준비 snapshot의 candidate ID 중복을 거부한다")
    void rejectsDuplicateCandidateIds() {
        PreparationAnalysisRequest duplicate = new PreparationAnalysisRequest(
            2,
            "snapshot-1",
            site(),
            List.of(new Section(
                "section-actions",
                null,
                null,
                List.of(action("same-action")),
                List.of(new Item("item-1", List.of(action("same-action"))))
            ))
        );

        assertThatThrownBy(() -> service().analyze(duplicate))
            .isInstanceOf(InvalidSnapshotException.class);
    }

    @Test
    @DisplayName("준비 snapshot의 section ID 중복을 거부한다")
    void rejectsDuplicateSectionIds() {
        PreparationAnalysisRequest duplicate = new PreparationAnalysisRequest(
            2,
            "snapshot-1",
            site(),
            List.of(
                section("same-section", null),
                section("same-section", null)
            )
        );

        assertThatThrownBy(() -> service().analyze(duplicate))
            .isInstanceOf(InvalidSnapshotException.class);
    }

    @Test
    @DisplayName("parent 관계와 item ID 중복은 프론트가 정제한 snapshot을 신뢰한다")
    void acceptsParentRelationshipsAndDuplicateItemIds() {
        PreparationAnalysisRequest relaxed = new PreparationAnalysisRequest(
            2,
            "snapshot-1",
            site(),
            List.of(
                section("missing-parent", "unknown-section", "same-item"),
                section("self-parent", "self-parent", "same-item"),
                section("cycle-a", "cycle-b", null),
                section("cycle-b", "cycle-a", null)
            )
        );

        PreparationAnalysisResponse response = service().analyze(relaxed);

        assertUnavailable(response);
    }

    private static PreparationAnalysisService service() {
        return new PreparationAnalysisService(
            TestRouters.router((host, path) ->
                new com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider.NotRegistered()));
    }

    private static void assertUnavailable(PreparationAnalysisResponse response) {
        assertThat(response.mode()).isEqualTo(Mode.GENERIC);
        assertThat(response.analysisStatus()).isEqualTo(AnalysisStatus.PARTIAL);
        assertThat(response.warningCodes()).containsExactly(WarningCode.LLM_UNAVAILABLE);
        assertThat(response.preparationPlans()).isEmpty();
    }

    private static PreparationAnalysisRequest emptyRequest() {
        return new PreparationAnalysisRequest(
            2,
            "snapshot-1",
            site(),
            List.of(section("section-actions", null))
        );
    }

    private static PreparationAnalysisRequest request() {
        ActionCandidate directAction = action("action-direct");
        return new PreparationAnalysisRequest(
            2,
            "snapshot-1",
            site(),
            List.of(
                new Section(
                    "section-actions",
                    null,
                    "버튼",
                    List.of(directAction),
                    List.of(new Item("item-1", List.of(action("action-item"))))
                ),
                section("section-target", "section-actions")
            )
        );
    }

    private static Section section(String sectionId, String parentSectionId) {
        return section(sectionId, parentSectionId, null);
    }

    private static Section section(
        String sectionId,
        String parentSectionId,
        String itemId
    ) {
        return new Section(
            sectionId,
            parentSectionId,
            null,
            List.of(),
            itemId == null ? null : List.of(new Item(itemId, List.of()))
        );
    }

    private static ActionCandidate action(String candidateId) {
        return new ActionCandidate(
            candidateId,
            FormElement.BUTTON,
            FormControl.BUTTON,
            Visibility.VISIBLE,
            "합성 버튼",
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
