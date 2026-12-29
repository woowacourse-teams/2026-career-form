package com.careerform.formanalysis.generic.interaction;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider;
import com.careerform.formanalysis.generic.interaction.application.port.InteractionAnalyzer;
import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest;
import com.careerform.formanalysis.generic.interaction.api.dto.response.InteractionDecisionResponse;
import com.careerform.formanalysis.ai.config.AnalysisProviderSelection;
import com.careerform.formanalysis.generic.interaction.application.service.InteractionDecisionService;
import com.careerform.formanalysis.generic.interaction.application.mapper.InteractionAliasMapper;
import com.careerform.formanalysis.policy.application.routing.TestRouters;

import tools.jackson.databind.ObjectMapper;

class ResultInteractionContractTest {
    @ParameterizedTest
    @ValueSource(strings = {"CONTAINER", "ITEM", "ACTION"})
    void acceptsFiniteResultStructuresWithoutResultData(String kind) {
        String control = kind.equals("ACTION") ? "button" : kind.toLowerCase();
        String json = """
            {"schemaVersion":2,"snapshotId":"local-snapshot","site":{"host":"example.test","pathPattern":"/apply"},
            "decisions":[{"decisionId":"shape","role":"SEARCH_RESULT_%s",
            "canonicalFieldKey":"education.university.schoolName","candidates":[{
            "candidateId":"local-shape","element":"custom","control":"%s","visibility":"visible",
            "relationToTarget":"DIALOG_CONTROL","structure":{"tag":"div","ariaRole":"none",
            "activation":"inline-click","depth":1,"childCount":0}}]}]}
            """.formatted(kind, control);
        ObjectMapper mapper = new ObjectMapper();
        InteractionDecisionRequest request = mapper.readValue(json, InteractionDecisionRequest.class);
        InteractionDecisionService service = new InteractionDecisionService(Optional.of(batch -> {
            assertThat(mapper.writeValueAsString(batch)).contains("inline-click")
                .doesNotContain("local-snapshot", "example.test", "local-shape");
            return new InteractionAnalyzer.Resolution(2, batch.decisions().stream()
                .map(d -> (InteractionAnalyzer.Result) new InteractionAnalyzer.Selected(
                    d.decisionId(), d.role(), d.candidates().getFirst().candidateId())).toList());
        }), TestRouters.router((host, path) -> new CompanyFormPolicyProvider.NotRegistered()),
            new InteractionAliasMapper(),
            AnalysisProviderSelection.alwaysEnabled());
        assertThat(service.decide(request).status()).isEqualTo(InteractionDecisionResponse.Status.COMPLETE);
    }
}
