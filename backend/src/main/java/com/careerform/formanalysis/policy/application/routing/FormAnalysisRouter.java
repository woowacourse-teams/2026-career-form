package com.careerform.formanalysis.policy.application.routing;

import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.adapter.CompanyResolverFactory;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest;
import com.careerform.formanalysis.adapter.field.application.resolver.FieldMappingResolver;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest;
import com.careerform.formanalysis.adapter.preparation.application.resolver.PreparationResolver;
import com.careerform.formanalysis.policy.application.routing.AnalysisRouteObserver.Operation;
import com.careerform.formanalysis.policy.application.routing.CompanyPolicyLocator.LocatedPolicy;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy;
import com.careerform.formanalysis.policy.domain.ExecutionPolicy;

@Component
@RequiredArgsConstructor
public final class FormAnalysisRouter {

    private static final Logger log = LoggerFactory.getLogger(FormAnalysisRouter.class);

    private final CompanyPolicyLocator locator;
    private final Optional<AnalysisRouteObserver> observer;

    public ActionRoute route(PreparationAnalysisRequest request) {
        LocatedPolicy found = locator.locate(request.site().host(), request.site().pathPattern())
            .checkStructure(policy -> policy.matches(request));
        CompanyFormPolicy policy = found.policy();
        if (found.kind() != RouteKind.ADAPTER) {
            return reported(new ActionRoute(found.kind(), null, found.greetingCandidate()), policy);
        }
        return reported(new ActionRoute(RouteKind.ADAPTER, CompanyResolverFactory.actionResolver(policy), policy.greeting()), policy);
    }

    public FieldRoute route(FieldsAnalysisRequest request) {
        LocatedPolicy found = locator.locate(request.site().host(), request.site().pathPattern())
            .checkStructure(policy -> policy.matches(request));
        CompanyFormPolicy policy = found.policy();
        if (found.kind() != RouteKind.ADAPTER) {
            return reported(new FieldRoute(found.kind(), null), policy, found.greeting());
        }
        FieldRoute route = new FieldRoute(
            RouteKind.ADAPTER, CompanyResolverFactory.fieldResolver(policy), policy.greeting(),
            policy.executionPolicyFor(request.site().pathPattern()));
        return reported(route, policy, found.greeting());
    }

    public GenericRouteKind routeGeneric(String host, String pathPattern) {
        // 범용 전용 요청은 회사 정책의 구조가 아니므로, 범용 대체 정책은 여기서 물러난다.
        LocatedPolicy found = locator.locate(host, pathPattern)
            .checkStructure(policy -> !policy.fallsBackToGeneric());
        CompanyFormPolicy policy = found.policy();
        notifyObserver(Operation.INTERACTION, found.kind(), found.greeting(), policy);
        if (policy != null) {
            return GenericRouteKind.STATIC_POLICY_PRESENT;
        }
        if (found.kind() == RouteKind.GENERIC) {
            return GenericRouteKind.GENERIC;
        }
        return GenericRouteKind.POLICY_UNAVAILABLE;
    }

    private ActionRoute reported(ActionRoute route, CompanyFormPolicy policy) {
        boolean greeting = route.greeting() || (policy != null && policy.greeting());
        notifyObserver(Operation.PREPARATION, route.kind(), greeting, policy);
        return route;
    }

    private FieldRoute reported(FieldRoute route, CompanyFormPolicy policy, boolean greeting) {
        notifyObserver(Operation.FIELDS, route.kind(), greeting, policy);
        return route;
    }

    private void notifyObserver(Operation operation, RouteKind kind, boolean greeting, CompanyFormPolicy policy) {
        try {
            observer.ifPresent(value -> value.selected(AnalysisRouteObserver.Decision.of(
                operation, kind, greeting, policy == null ? null : policy.companyKey(),
                policy == null ? null : policy.version())));
        } catch (RuntimeException exception) {
            log.warn("QUALITY_ROUTE_OBSERVATION_UNAVAILABLE operation={}", operation);
        }
    }

    public record ActionRoute(RouteKind kind, PreparationResolver resolver, boolean greeting) {

        public ActionRoute(RouteKind kind, PreparationResolver resolver) {
            this(kind, resolver, false);
        }

        public boolean adapter() {
            return kind == RouteKind.ADAPTER;
        }
    }

    public record FieldRoute(
        RouteKind kind,
        FieldMappingResolver resolver,
        boolean greeting,
        ExecutionPolicy executionPolicy
    ) {
        public FieldRoute(RouteKind kind, FieldMappingResolver resolver, boolean greeting) {
            this(kind, resolver, greeting, null);
        }
        public FieldRoute(RouteKind kind, FieldMappingResolver resolver) {
            this(kind, resolver, false);
        }

        public boolean adapter() {
            return kind == RouteKind.ADAPTER;
        }
    }
}
