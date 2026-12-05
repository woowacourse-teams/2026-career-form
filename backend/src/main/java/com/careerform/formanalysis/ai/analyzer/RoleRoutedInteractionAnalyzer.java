package com.careerform.formanalysis.ai.analyzer;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;

import com.careerform.formanalysis.ai.config.AnalysisProviderSelection;
import com.careerform.formanalysis.ai.provider.AnalysisProviderRegistry;
import com.careerform.formanalysis.common.domain.match.Result;
import com.careerform.formanalysis.common.exception.AnalysisFailedException;
import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest.Role;
import com.careerform.formanalysis.generic.interaction.application.port.InteractionAnalyzer;

/**
 * 버튼·선택지 결정을 역할별로 나눠 설정된 모델에 맡기고 결과를 원래 순서로 합친다. 직접 모델에 묻지 않는다.
 * 검색 역할은 search-provider, 달력·구조 역할은 calendar-provider 이름으로 등록부에서 찾는다.
 */
public final class RoleRoutedInteractionAnalyzer implements InteractionAnalyzer {

    private final AnalysisProviderSelection selection;
    private final Map<String, InteractionAnalyzer> analyzers = new LinkedHashMap<>();

    public RoleRoutedInteractionAnalyzer(AnalysisProviderSelection selection, AnalysisProviderRegistry registry) {
        this.selection = selection;
        for (String provider : List.of(selection.searchProvider(), selection.calendarProvider())) {
            analyzers.put(provider, registry.interaction(provider)
                .orElseThrow(() -> new IllegalStateException("Incomplete or mixed analysis provider configuration")));
        }
    }

    @Override
    public Resolution decide(Batch batch) {
        Map<String, List<Decision>> groups = new LinkedHashMap<>();
        for (Decision decision : batch.decisions()) {
            groups.computeIfAbsent(providerFor(decision.role()), ignored -> new ArrayList<>()).add(decision);
        }
        Map<String, Result> combined = new LinkedHashMap<>();
        for (Entry<String, List<Decision>> entry : groups.entrySet()) {
            Resolution resolution =
                analyzers.get(entry.getKey()).decide(new Batch(batch.schemaVersion(), entry.getValue()));
            if (resolution == null || resolution.schemaVersion() != batch.schemaVersion() || resolution.results() == null
                || resolution.results().size() != entry.getValue().size()) throw invalid();
            for (Result result : resolution.results()) {
                if (result == null || entry.getValue().stream().noneMatch(d -> d.decisionId().equals(result.decisionId())
                    && d.role() == result.role()) || combined.putIfAbsent(result.decisionId(), result) != null) throw invalid();
            }
        }
        return new Resolution(batch.schemaVersion(), batch.decisions().stream().map(d -> combined.get(d.decisionId())).toList());
    }

    private String providerFor(Role role) {
        return switch (role) {
            case SEARCH_POPUP_OPENER, SEARCH_QUERY_INPUT, SEARCH_SUBMIT,
                SEARCH_RESULT_CONTAINER, SEARCH_RESULT_ITEM, SEARCH_RESULT_ACTION -> selection.searchProvider();
            case CALENDAR_OPENER, CALENDAR_YEAR_TRIGGER, CALENDAR_YEAR_CONTROL,
                CALENDAR_MONTH_CONTROL, CALENDAR_DAY_CONTROL, CALENDAR_NAVIGATION,
                CALENDAR_APPLY, REPEAT_ADD, SECTION_REVEAL, ROW_KIND_OPTION -> selection.calendarProvider();
        };
    }

    private static AnalysisFailedException invalid() {
        return new AnalysisFailedException("Invalid routed interaction response");
    }
}
