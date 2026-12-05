package com.careerform.formanalysis.ai.analyzer.structured;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.ai.model.StructuredOutputModel;
import com.careerform.formanalysis.common.domain.match.Result;
import com.careerform.formanalysis.common.exception.AnalysisFailedException;
import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest.Role;
import com.careerform.formanalysis.generic.interaction.application.port.InteractionAnalyzer;

/**
 * 버튼·선택지 결정을 구조화 출력 형식으로 묻는다. 후보 중 하나를 고르거나 기권한 결과를 JSON 스키마로 받는다.
 * 같은 형식을 쓰는 모델이면 공급자와 무관하다. 범용 구조 역할(행 추가·섹션 펼치기·행 종류)은 이 형식의 프롬프트가 다루지 않는다.
 */
@RequiredArgsConstructor
public final class StructuredInteractionAnalyzer
    implements InteractionAnalyzer {

    private static final String INVALID_RESPONSE_MESSAGE =
        "LLM 동적 판단 응답 계약을 확인할 수 없습니다";
    private static final String UNSUPPORTED_ROLE_MESSAGE =
        "UNSUPPORTED: 구조화 출력 동적 판단은 범용 구조 역할을 지원하지 않습니다";
    private static final Set<Role> UNSUPPORTED_ROLES =
        Set.of(Role.REPEAT_ADD, Role.SECTION_REVEAL, Role.ROW_KIND_OPTION);
    public static final String SYSTEM_PROMPT = """
        Choose roles from a bounded, de-identified application-form observation.
        Return every decision exactly once, either in selections or abstentions.
        A selection contains only decisionId, the requested role, and one candidateId
        from that decision's observed candidates. Abstain whenever the role is
        ambiguous, unsupported, hidden, disabled, inert, readonly, or structurally
        unrelated. SEARCH_POPUP_OPENER selects only a visible enabled button-like
        control in the target field group or repeat row. SEARCH_QUERY_INPUT selects
        only a visible writable text/search input in the dialog. SEARCH_SUBMIT selects
        only a visible enabled search submit control in the dialog. CALENDAR_OPENER
        selects only a visible enabled control in the target field group or repeat row.
        Calendar roles use only calendarStructure: YEAR_TRIGGER requires none, YEAR_CONTROL
        requires year-options, MONTH_CONTROL requires month-options, DAY_CONTROL requires day-grid,
        NAVIGATION requires previous or next, and APPLY requires apply. Calendar controls
        must be mechanically activatable and owned by the bounded target surface. Do not
        invent selectors, identifiers, values, actions, code, results, or execution claims.
        The browser performs all DOM actions and verifies every effect locally.
        SEARCH_RESULT_CONTAINER, SEARCH_RESULT_ITEM and SEARCH_RESULT_ACTION classify
        structural shapes shared across the complete result set, never an answer row.
        Use only finite structure evidence. A result action requires mechanical activation
        evidence. Result data is absent; the browser compares it locally after classification.
        """;

    private final StructuredOutputModel model;

    @Override
    public Resolution decide(Batch batch) {
        if (batch.decisions().stream().anyMatch(decision -> UNSUPPORTED_ROLES.contains(decision.role()))) {
            throw new AnalysisFailedException(UNSUPPORTED_ROLE_MESSAGE);
        }
        ProviderOutput output = model.generate(
            SYSTEM_PROMPT,
            batch,
            ProviderOutput.class
        );
        try {
            List<Result> results = new ArrayList<>();
            output.selections().forEach(selection -> results.add(
                new Selected(
                    selection.decisionId(),
                    selection.role(),
                    selection.candidateId()
                )
            ));
            output.abstentions().forEach(abstention -> results.add(
                new Abstained(abstention.decisionId(), abstention.role())
            ));
            return new Resolution(
                output.schemaVersion(),
                results
            );
        }
        catch (RuntimeException exception) {
            throw new AnalysisFailedException(INVALID_RESPONSE_MESSAGE);
        }
    }

    public record ProviderOutput(
        int schemaVersion,
        List<Selection> selections,
        List<Abstention> abstentions
    ) {
    }

    public record Selection(String decisionId, Role role, String candidateId) {
    }

    public record Abstention(String decisionId, Role role) {
    }
}
