package com.careerform.formanalysis.generic.field.application.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.careerform.formanalysis.common.domain.FieldInteractionPolicy;
import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.common.domain.SectionCategories;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.generic.field.api.dto.response.GenericFieldsResponse.Diagnostics;
import com.careerform.formanalysis.generic.field.api.dto.response.GenericFieldsResponse.Field;
import com.careerform.formanalysis.generic.field.api.dto.response.GenericFieldsResponse;
import com.careerform.formanalysis.generic.field.application.mapper.GenericFieldsMapper;
import com.careerform.formanalysis.generic.field.application.port.Exchange;
import com.careerform.formanalysis.generic.field.application.port.FieldAnalyzer;
import com.careerform.formanalysis.generic.field.application.port.FieldObservations;
import com.careerform.formanalysis.generic.field.application.port.FieldPolicies;
import com.careerform.formanalysis.generic.field.application.port.PolicyLookup;
import com.careerform.formanalysis.generic.field.application.port.Reasked;
import com.careerform.formanalysis.generic.field.application.validator.GenericFieldsRequestValidator;
import com.careerform.formanalysis.generic.field.domain.FieldMapping;
import com.careerform.formanalysis.generic.field.domain.FieldMappings;
import com.careerform.formanalysis.generic.field.domain.GenericFieldPolicy;
import com.careerform.formanalysis.generic.field.domain.rule.CorrectionPipeline.Inferences;
import com.careerform.formanalysis.generic.field.domain.rule.CorrectionPipeline;
import com.careerform.formanalysis.generic.field.domain.signature.SiteKey;
import com.careerform.formanalysis.policy.application.routing.FormAnalysisRouter;
import com.careerform.formanalysis.policy.application.routing.GenericRouteKind;

@Service
public final class GenericFieldsService {

    private static final Logger log = LoggerFactory.getLogger(GenericFieldsService.class);

    private final Optional<FieldAnalyzer> analyzer;
    private final FormAnalysisRouter router;
    private final CorrectionPipeline pipeline;
    private final SectionCategories categories;
    private final GenericFieldsMapper mapper;
    private final Optional<FieldPolicies> policies;
    private final Optional<FieldObservations> observations;

    public GenericFieldsService(
        Optional<FieldAnalyzer> analyzer,
        FormAnalysisRouter router,
        FieldInteractionPolicy interactionPolicy,
        ProfileFields profileFields,
        Optional<FieldPolicies> policies,
        Optional<FieldObservations> observations
    ) {
        this.analyzer = analyzer;
        this.router = router;
        this.pipeline = new CorrectionPipeline(profileFields);
        this.categories = new SectionCategories(profileFields);
        this.mapper = new GenericFieldsMapper(new GenericFieldPolicy(interactionPolicy, profileFields));
        this.policies = policies;
        this.observations = observations;
    }

    /** 사이트 정책을 보지 않고 관측도 넘기지 않는 서비스. 평가 실행은 AI의 답만 재야 하므로 이것을 쓴다. */
    public static GenericFieldsService withoutPolicies(
        Optional<FieldAnalyzer> analyzer,
        FormAnalysisRouter router,
        FieldInteractionPolicy interactionPolicy,
        ProfileFields profileFields
    ) {
        return new GenericFieldsService(analyzer, router, interactionPolicy, profileFields, Optional.empty(),
            Optional.empty());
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
        return analyzeGeneric(request);
    }

    private GenericFieldsResponse analyzeGeneric(GenericFieldsRequest request) {
        long startedAt = System.nanoTime();
        PolicyLookup lookup = lookUp(request);
        PolicyAnswers policy = PolicyAnswers.of(lookup, request, categories);
        Map<String, FieldMapping> mappings = new HashMap<>();
        pipeline.beforeModel(request, mappings);
        // 구조만으로 정한 답은 정책의 답도 모델의 답도 덮어쓰지 않고, 정책이 정한 칸은 모델의 답이 덮어쓰지 않는다.
        policy.aiSlot().forEach(mappings::putIfAbsent);
        FieldMappings answer = askModel(request, policy.candidateIds());
        answer.mappings().forEach(mappings::putIfAbsent);
        Map<String, FieldMapping> aiSlot = Map.copyOf(mappings);
        Inferences inferences = pipeline.afterModel(request, mappings);
        List<Field> fields = mapper.inRequestOrder(request, policy.fixed(mappings), policy.fixed(inferences));
        Diagnostics diagnostics = new Diagnostics(answer.modelCalls(), elapsedMs(startedAt));
        handOff(new Exchange(lookup, request, aiSlot, fields, answer.completeSections(), answer.callFailed(),
            () -> reask(request)));
        return GenericFieldsResponse.complete(request.snapshotId(), fields, diagnostics);
    }

    private static long elapsedMs(long startedAt) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
    }

    /**
     * 감시가 쓰는 길. 정책을 보지 않고 요청 전체를 AI에 물어, 구조 규칙의 답을 먼저 넣은 보정 전의 답을 만든다.
     * 응답을 만들 때의 답과 같은 자리의 값이어서 정책에 든 AI 자리의 답과 그대로 견줄 수 있다.
     */
    private Reasked reask(GenericFieldsRequest request) {
        Map<String, FieldMapping> mappings = new HashMap<>();
        pipeline.beforeModel(request, mappings);
        FieldMappings answer = askModel(request, Set.of());
        answer.mappings().forEach(mappings::putIfAbsent);
        return new Reasked(mappings, answer.completeSections(), answer.modelCalls());
    }

    /** 정책이 정한 칸이 없으면 지금처럼 요청 전체를 묻고, 있으면 그 칸을 빼고 묻는다. */
    private FieldMappings askModel(GenericFieldsRequest request, Set<String> decidedCandidateIds) {
        if (analyzer.isEmpty()) {
            return FieldMappings.empty();
        }
        if (decidedCandidateIds.isEmpty()) {
            return analyzer.get().resolve(request);
        }
        return analyzer.get().resolveUndecided(request, decidedCandidateIds);
    }

    /** 사이트 정책을 읽는다. 읽다가 실패해도 요청은 AI의 답으로 끝내야 하므로 정책이 없는 것으로 본다. */
    private PolicyLookup lookUp(GenericFieldsRequest request) {
        SiteKey site = SiteKey.from(request.site());
        if (policies.isEmpty()) {
            return PolicyLookup.unavailable(site);
        }
        try {
            return policies.get().lookUp(request);
        }
        catch (RuntimeException exception) {
            log.warn("GENERIC_FIELDS_POLICY_LOOKUP_FAILED failure={}", exception.getClass().getSimpleName());
            return PolicyLookup.unavailable(site);
        }
    }

    /** 끝난 요청을 관측에 넘긴다. 넘기다 실패해도 응답은 그대로 나간다. */
    private void handOff(Exchange exchange) {
        if (observations.isEmpty() || !exchange.lookup().recordable()) {
            return;
        }
        try {
            observations.get().handOff(exchange);
        }
        catch (RuntimeException exception) {
            log.warn("GENERIC_FIELDS_OBSERVATION_HANDOFF_FAILED failure={}", exception.getClass().getSimpleName());
        }
    }
}
