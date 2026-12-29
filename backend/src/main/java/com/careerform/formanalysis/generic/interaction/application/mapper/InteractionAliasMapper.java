package com.careerform.formanalysis.generic.interaction.application.mapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.careerform.formanalysis.common.masking.RawLabelMask;
import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest;
import com.careerform.formanalysis.generic.interaction.application.port.InteractionAnalyzer.Abstained;
import com.careerform.formanalysis.generic.interaction.application.port.InteractionAnalyzer.Batch;
import com.careerform.formanalysis.generic.interaction.application.port.InteractionAnalyzer.Resolution;
import com.careerform.formanalysis.generic.interaction.application.port.InteractionAnalyzer.Result;
import com.careerform.formanalysis.generic.interaction.application.port.InteractionAnalyzer.Selected;
import com.careerform.formanalysis.generic.interaction.application.port.InteractionAnalyzer;

@Component
public final class InteractionAliasMapper {

    public AliasedBatch toAliasedBatch(InteractionDecisionRequest request) {
        List<InteractionAnalyzer.Decision> decisions = new ArrayList<>();
        Map<String, OriginalDecision> originals = new LinkedHashMap<>();
        for (int decisionIndex = 0;
            decisionIndex < request.decisions().size();
            decisionIndex++) {
            InteractionDecisionRequest.Decision decision = request.decisions()
                .get(decisionIndex);
            String decisionAlias = "d" + (decisionIndex + 1);
            List<InteractionAnalyzer.Candidate> candidates =
                new ArrayList<>();
            Map<String, String> candidateIds = new LinkedHashMap<>();
            for (int candidateIndex = 0;
                candidateIndex < decision.candidates().size();
                candidateIndex++) {
                InteractionDecisionRequest.Candidate candidate = decision
                    .candidates()
                    .get(candidateIndex);
                String candidateAlias = "c" + (decisionIndex + 1)
                    + "_" + (candidateIndex + 1);
                candidates.add(project(candidateAlias, candidate,
                    decision.role().searchResult(),
                    decision.role().calendar()));
                candidateIds.put(candidateAlias, candidate.candidateId());
            }
            decisions.add(InteractionAnalyzer.Decision.of(
                decisionAlias,
                decision.role(),
                decision.canonicalFieldKey(),
                candidates,
                decision.targetKind()
            ));
            originals.put(
                decisionAlias,
                new OriginalDecision(decision.decisionId(), candidateIds)
            );
        }
        return new AliasedBatch(
            Batch.of(
                request.schemaVersion(),
                decisions
            ),
            originals
        );
    }

    private InteractionAnalyzer.Candidate project(
        String candidateAlias,
        InteractionDecisionRequest.Candidate candidate,
        boolean resultRole,
        boolean calendarRole
    ) {
        List<InteractionAnalyzer.SemanticLabel> labels = new ArrayList<>();
        if (!resultRole && !calendarRole && candidate.semanticContext() != null
            && candidate.semanticContext().labels() != null) {
            for (InteractionDecisionRequest.SemanticLabel label
                : candidate.semanticContext().labels()) {
                String masked = maskLabel(label.text());
                if (masked != null) {
                    labels.add(InteractionAnalyzer.SemanticLabel.of(
                        label.source().name().toLowerCase(Locale.ROOT)
                            .replace('_', '-'),
                        masked
                    ));
                }
            }
        }
        return InteractionAnalyzer.Candidate.of(
            candidateAlias,
            candidate.element(),
            candidate.control(),
            candidate.visibility(),
            Boolean.TRUE.equals(candidate.disabled()),
            Boolean.TRUE.equals(candidate.readonly()),
            Boolean.TRUE.equals(candidate.inert()),
            candidate.relationToTarget(),
            labels,
            !resultRole && !calendarRole && candidate.semanticContext() != null
                && Boolean.TRUE.equals(candidate.semanticContext().required()),
            resultRole ? candidate.structure() : null,
            calendarRole ? candidate.calendarStructure() : null
        );
    }

    private static String maskLabel(String raw) {
        return RawLabelMask.mask(raw);
    }

    public record AliasedBatch(
        Batch batch,
        Map<String, OriginalDecision> originals
    ) {
        public AliasedBatch {
            originals = Map.copyOf(originals);
        }

        public Resolution restoreOriginalIds(
            Resolution resolution
        ) {
            return Resolution.of(
                resolution.schemaVersion(),
                resolution.results().stream()
                    .<Result>map(result -> {
                        OriginalDecision original = originals.get(
                            result.decisionId()
                        );
                        if (result
                            instanceof Selected selected) {
                            return Selected.of(
                                original.decisionId(),
                                selected.role(),
                                original.candidateIds().get(
                                    selected.candidateId()
                                )
                            );
                        }
                        return Abstained.of(
                            original.decisionId(),
                            result.role()
                        );
                    }).toList()
            );
        }
    }

    private record OriginalDecision(
        String decisionId,
        Map<String, String> candidateIds
    ) {
        OriginalDecision {
            candidateIds = Map.copyOf(candidateIds);
        }
    }
}
