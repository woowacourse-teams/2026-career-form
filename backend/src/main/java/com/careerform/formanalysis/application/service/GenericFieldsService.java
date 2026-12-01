package com.careerform.formanalysis.application.service;

import static com.careerform.formanalysis.application.rule.GenericMappingSupport.allFields;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import org.springframework.stereotype.Service;

import com.careerform.formanalysis.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.api.dto.request.GenericFieldsRequest.FieldCandidate;
import com.careerform.formanalysis.api.dto.request.GenericFieldsRequest.Section;
import com.careerform.formanalysis.api.dto.response.GenericFieldsResponse;
import com.careerform.formanalysis.api.dto.response.GenericFieldsResponse.Diagnostics;
import com.careerform.formanalysis.api.dto.response.GenericFieldsResponse.Field;
import com.careerform.formanalysis.api.dto.response.GenericFieldsResponse.Inference;
import com.careerform.formanalysis.api.dto.response.GenericFieldsResponse.Reason;
import com.careerform.formanalysis.application.routing.FormAnalysisRouter;
import com.careerform.formanalysis.application.routing.GenericRouteKind;
import com.careerform.formanalysis.application.rule.GenericAbstainRules;
import com.careerform.formanalysis.application.rule.GenericAdmissionRule;
import com.careerform.formanalysis.application.rule.GenericKeyRules;
import com.careerform.formanalysis.application.rule.GenericLanguageResultRule;
import com.careerform.formanalysis.application.rule.GenericPairedDateRule;
import com.careerform.formanalysis.application.rule.GenericPersonalRules;
import com.careerform.formanalysis.application.validator.GenericFieldsRequestValidator;
import com.careerform.formanalysis.domain.FieldInteractionPolicy;
import com.careerform.formanalysis.domain.GenericFieldPolicy;
import com.careerform.formanalysis.domain.GenericFieldPolicy.Assessment;
import com.careerform.formanalysis.domain.SupportedProfileFields;
import com.careerform.formanalysis.infrastructure.llm.ChoiceFieldResolver;
import com.careerform.formanalysis.infrastructure.llm.ChoiceFieldResolver.Mapping;
import com.careerform.formanalysis.infrastructure.llm.ChoiceFieldResolver.Resolution;

@Service
public final class GenericFieldsService {

    private final Optional<ChoiceFieldResolver> resolver;
    private final FormAnalysisRouter router;
    private final GenericFieldPolicy fieldPolicy;
    private final GenericKeyRules keyRules;
    private final GenericPersonalRules personalRules;
    private final GenericAdmissionRule admissionRule;
    private final GenericPairedDateRule pairedDateRule;

    public GenericFieldsService(
        Optional<ChoiceFieldResolver> resolver,
        FormAnalysisRouter router,
        FieldInteractionPolicy interactionPolicy,
        SupportedProfileFields supportedProfileFields
    ) {
        this.resolver = resolver;
        this.router = router;
        this.fieldPolicy = new GenericFieldPolicy(interactionPolicy, supportedProfileFields);
        this.keyRules = new GenericKeyRules(supportedProfileFields);
        this.personalRules = new GenericPersonalRules(supportedProfileFields);
        this.admissionRule = new GenericAdmissionRule(supportedProfileFields);
        this.pairedDateRule = new GenericPairedDateRule(supportedProfileFields);
    }

    public GenericFieldsResponse analyze(GenericFieldsRequest request) {
        GenericFieldsRequestValidator.validate(request);
        GenericRouteKind route = router.routeGeneric(request.site().host(), request.site().pathPattern());
        if (route == GenericRouteKind.STATIC_POLICY_PRESENT) {
            return GenericFieldsResponse.staticPolicyPresent(request.snapshotId());
        }
        if (route == GenericRouteKind.POLICY_UNAVAILABLE) {
            return GenericFieldsResponse.policyUnavailable(request.snapshotId());
        }
        long startedAt = System.nanoTime();
        Map<String, Mapping> mappings = new HashMap<>();
        keyRules.applyCertificateDates(request, mappings);
        int jevCalls = 0;
        if (resolver.isPresent()) {
            Resolution resolution = resolver.get().resolve(request);
            resolution.mappings().forEach(mappings::putIfAbsent);
            jevCalls = resolution.modelCalls();
        }
        keyRules.applyStructureKeys(request, mappings);
        keyRules.applyCertificateNumbers(request, mappings);
        for (Section section : request.sections()) {
            List<FieldCandidate> candidates = allFields(section);
            personalRules.apply(section, candidates, mappings);
            admissionRule.apply(section, candidates, mappings);
            GenericAbstainRules.dropStatusOnNonYesNoChoices(candidates, mappings);
        }
        GenericAbstainRules.keepNamesOutOfTextAreas(request, mappings);
        Set<String> inferred = new HashSet<>();
        Map<String, Inference> resultTargets = new HashMap<>();
        for (Section section : request.sections()) {
            pairedDateRule.infer(section.fields(), mappings, inferred);
            GenericLanguageResultRule.mark(section.fields(), mappings, resultTargets);
            if (section.items() != null) {
                section.items().forEach(item -> {
                    pairedDateRule.infer(item.fields(), mappings, inferred);
                    GenericLanguageResultRule.mark(item.fields(), mappings, resultTargets);
                });
            }
        }
        List<Field> fields = new ArrayList<>();
        for (FieldCandidate candidate : request.fieldCandidatesInTraversalOrder()) {
            Mapping mapping = mappings.get(candidate.candidateId());
            if (mapping == null) {
                mapping = new Mapping(null, 0.0, false, Reason.LLM_UNAVAILABLE);
            }
            Assessment assessment =
                fieldPolicy.assess(candidate, mapping.profileFieldKey(), mapping.binding(),
                    request.supportedWriteCommands());
            fields.add(new Field(candidate.candidateId(), mapping.profileFieldKey(), mapping.confidence(),
                mapping.categoryConfirmed(), mapping.reason(), assessment.autofillPolicy(),
                assessment.interactionStatus(), assessment.writePlan(), mapping.binding(),
                inferred.contains(candidate.candidateId()) ? Inference.PAIRED_DATE
                    : resultTargets.get(candidate.candidateId())));
        }
        long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
        return GenericFieldsResponse.complete(request.snapshotId(), fields, new Diagnostics(jevCalls, elapsedMs));
    }
}
