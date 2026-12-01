package com.careerform.formanalysis.infrastructure.ai.jev.resolver;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.api.dto.request.PreparationAnalysisRequest;
import com.careerform.formanalysis.api.dto.request.PreparationAnalysisRequest.ActionCandidate;
import com.careerform.formanalysis.api.dto.request.PreparationAnalysisRequest.FormControl;
import com.careerform.formanalysis.api.dto.request.PreparationAnalysisRequest.Section;
import com.careerform.formanalysis.application.port.ActionResolver;
import com.careerform.formanalysis.config.SelectedJev;
import com.careerform.formanalysis.domain.masking.ProviderSemanticSanitizer;
import com.careerform.formanalysis.infrastructure.ai.jev.client.JevClient;
import com.careerform.formanalysis.infrastructure.ai.jev.client.JevClient.Choice;

@Component
@Conditional(SelectedJev.class)
@RequiredArgsConstructor
public final class JevActionResolver implements ActionResolver {

    private static final String ADD = "ADD";
    private static final String REVEAL_PREFIX = "REVEAL_";

    public static final String ABSTAIN_CRITERION =
        "No safe preparation action; search/save/submit/reset/auth/file/selection are not preparation.";
    public static final String ADD_CRITERION = "Explicit add-one-repeatable-entry button with a clear repeat-group relationship.";

    public static String instructions(String id) {
        return "Classify only actions." + id + ". Use ABSTAIN when evidence or section relationship is ambiguous. Never execute anything.";
    }

    private final JevClient client;

    /** 요청을 모델에 보낼 모양으로 모은 것. 별칭으로 원래 후보와 섹션을 되찾는다. */
    private static final class Observed {
        private final Map<String, ActionCandidate> candidates = new LinkedHashMap<>();
        private final Map<String, Object> actions = new LinkedHashMap<>();
        private final Map<String, Object> sections = new LinkedHashMap<>();
        private final Map<String, String> sectionIds = new LinkedHashMap<>();
        private final Map<String, String> criteria = new LinkedHashMap<>();

        private void add(ActionCandidate action, String sectionName, String sectionAlias, int row) {
            String id = "action_" + candidates.size();
            candidates.put(id, action);
            Map<String, Object> observation = JevObservations.action(sectionName, row, action);
            observation.put("sectionId", sectionAlias);
            actions.put(id, observation);
        }
    }

    @Override
    public Resolution resolve(PreparationAnalysisRequest request) {
        Observed observed = observe(request);
        Map<String, String> answers = client.choose(
            Map.of("actions", observed.actions, "sections", observed.sections), questions(observed));
        List<Result> results = observed.candidates.entrySet().stream()
            .map(entry -> toResult(entry.getValue(), answers.getOrDefault(entry.getKey(), JevClient.ABSTAIN), observed))
            .toList();
        return new Resolution(request.schemaVersion(), request.snapshotId(), results);
    }

    private static Observed observe(PreparationAnalysisRequest request) {
        Observed observed = new Observed();
        observed.criteria.put(JevClient.ABSTAIN, ABSTAIN_CRITERION);
        observed.criteria.put(ADD, ADD_CRITERION);
        JevSections sections = new JevSections(request.sections().stream().map(Section::sectionId));
        for (Section section : request.sections()) {
            observeSection(observed, sections, section);
        }
        return observed;
    }

    /** 제목이 있는 섹션은 펼치기 선택지가 된다. */
    private static void observeSection(Observed observed, JevSections sections, Section section) {
        String alias = sections.alias(section.sectionId());
        observed.sectionIds.put(alias, section.sectionId());
        String label = ProviderSemanticSanitizer.sanitize(section.displayName());
        if (label != null) {
            observed.criteria.put(REVEAL_PREFIX + alias, "Reveal existing section " + alias + ": " + label);
        }
        observed.sections.put(alias, sections.context(label, section.parentSectionId()));
        for (ActionCandidate action : section.actionCandidates()) {
            observed.add(action, section.displayName(), alias, -1);
        }
        if (section.items() == null) {
            return;
        }
        for (int row = 0; row < section.items().size(); row++) {
            for (ActionCandidate action : section.items().get(row).actionCandidates()) {
                observed.add(action, section.displayName(), alias, row);
            }
        }
    }

    /** 누를 수 있는 버튼만 묻는다. */
    private static Map<String, Choice> questions(Observed observed) {
        Map<String, Choice> questions = new LinkedHashMap<>();
        observed.candidates.forEach((id, action) -> {
            if (action.control() == FormControl.BUTTON && action.operable()) {
                questions.put(id, Choice.of(instructions(id), observed.criteria));
            }
        });
        return questions;
    }

    private static Result toResult(ActionCandidate action, String choice, Observed observed) {
        if (ADD.equals(choice)) {
            return new AddAction(action.candidateId());
        }
        if (choice.startsWith(REVEAL_PREFIX)) {
            String sectionAlias = choice.substring(REVEAL_PREFIX.length());
            return new RevealAction(action.candidateId(), observed.sectionIds.get(sectionAlias));
        }
        return new NoAction(action.candidateId());
    }
}
