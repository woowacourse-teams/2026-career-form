package com.careerform.formanalysis.infrastructure.ai.jev.resolver;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.api.dto.request.FieldsAnalysisRequest;
import com.careerform.formanalysis.api.dto.request.FieldsAnalysisRequest.FieldCandidate;
import com.careerform.formanalysis.api.dto.request.FieldsAnalysisRequest.Section;
import com.careerform.formanalysis.application.port.FieldMappingResolver;
import com.careerform.formanalysis.config.SelectedJev;
import com.careerform.formanalysis.domain.SupportedProfileFields;
import com.careerform.formanalysis.domain.masking.ProviderSemanticSanitizer;
import com.careerform.formanalysis.infrastructure.ai.jev.client.JevClient;
import com.careerform.formanalysis.infrastructure.ai.jev.client.JevClient.Choice;

@Component
@Conditional(SelectedJev.class)
@RequiredArgsConstructor
public final class JevFieldMappingResolver implements FieldMappingResolver {

    private static final List<String> NAME_RECIPES =
        List.of("KOREAN_FULL_NAME", "ENGLISH_FULL_NAME_GIVEN_FIRST", "ENGLISH_FULL_NAME_FAMILY_FIRST");

    public static final String ABSTAIN_CRITERION = "No supported unambiguous mapping, or insufficient de-identified meaning.";

    public static String instructions(String id) {
        return "Map only fields." + id + " using canonicalMeanings and confusionBoundaries. " +
            "Choose ABSTAIN for absent or ambiguous evidence. Do not split full names or invent values.";
    }

    private final JevClient client;
    private final SupportedProfileFields fields;

    /** 요청을 모델에 보낼 모양으로 모은 것. */
    private static final class Observed {
        private final Map<String, FieldCandidate> candidates = new LinkedHashMap<>();
        private final Map<String, Map<String, Object>> fields = new LinkedHashMap<>();
        private final Map<String, Object> sections = new LinkedHashMap<>();

        private void add(FieldCandidate field, String sectionName, String sectionAlias, int row) {
            String id = "field_" + candidates.size();
            candidates.put(id, field);
            Map<String, Object> observation = JevObservations.field(sectionName, row, field);
            observation.put("sectionId", sectionAlias);
            fields.put(id, observation);
        }
    }

    @Override
    public Resolution resolve(FieldsAnalysisRequest request) {
        Observed observed = observe(request);
        Map<String, String> answers = client.choose(state(observed), questions(observed));
        List<Result> results = observed.candidates.entrySet().stream()
            .map(entry -> toResult(entry.getValue(), answers.get(entry.getKey()), observed.fields.get(entry.getKey())))
            .toList();
        return new Resolution(request.schemaVersion(), request.snapshotId(), results);
    }

    private static Observed observe(FieldsAnalysisRequest request) {
        Observed observed = new Observed();
        JevSections sections = new JevSections(request.sections().stream().map(Section::sectionId));
        for (Section section : request.sections()) {
            observeSection(observed, sections, section);
        }
        return observed;
    }

    private static void observeSection(Observed observed, JevSections sections, Section section) {
        String alias = sections.alias(section.sectionId());
        String label = ProviderSemanticSanitizer.sanitize(section.displayName());
        observed.sections.put(alias, sections.context(label, section.parentSectionId()));
        for (FieldCandidate field : section.fields()) {
            observed.add(field, section.displayName(), alias, -1);
        }
        if (section.items() == null) {
            return;
        }
        for (int row = 0; row < section.items().size(); row++) {
            for (FieldCandidate field : section.items().get(row).fields()) {
                observed.add(field, section.displayName(), alias, row);
            }
        }
    }

    private Map<String, Object> state(Observed observed) {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("fields", observed.fields);
        state.put("sections", observed.sections);
        state.put("canonicalMeanings", fields.promptCatalog());
        state.put("confusionBoundaries", fields.promptGuidance());
        return state;
    }

    private Map<String, Choice> questions(Observed observed) {
        Map<String, String> criteria = criteria();
        Map<String, Choice> questions = new LinkedHashMap<>();
        observed.candidates.keySet().forEach(id -> questions.put(id, Choice.of(instructions(id), criteria)));
        return questions;
    }

    /** 프로필 키, 전체 이름 조합, 기권이 선택지다. */
    private Map<String, String> criteria() {
        Map<String, String> criteria = new LinkedHashMap<>();
        fields.keys().forEach(key -> criteria.put(key, "Direct canonical field: " + key));
        for (String recipe : NAME_RECIPES) {
            criteria.put(recipe, "Explicit combined full-name target using this exact order: " + recipe);
        }
        criteria.put(JevClient.ABSTAIN, ABSTAIN_CRITERION);
        return criteria;
    }

    private Result toResult(FieldCandidate candidate, String choice, Map<String, Object> observation) {
        if (JevClient.ABSTAIN.equals(choice) || JevObservations.conflicts(choice, observation)) {
            return new NoMatch(candidate.candidateId());
        }
        if (fields.contains(choice)) {
            return new Match(candidate.candidateId(), choice);
        }
        return new Match(candidate.candidateId(), new DerivedBinding(DerivedRecipe.valueOf(choice)));
    }
}
