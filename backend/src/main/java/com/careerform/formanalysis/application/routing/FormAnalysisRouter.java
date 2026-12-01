package com.careerform.formanalysis.application.routing;

import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.application.policyresolver.CompanyResolverFactory;
import com.careerform.formanalysis.application.port.routing.AnalysisRouteObserver;
import com.careerform.formanalysis.application.routing.CompanyPolicyLocator.LocatedPolicy;
import com.careerform.formanalysis.domain.companypolicy.CompanyFormPolicy;
import com.careerform.formanalysis.domain.companypolicy.HplaceApplicantSite;
import com.careerform.formanalysis.application.port.ActionResolver;
import com.careerform.formanalysis.application.port.routing.AnalysisRouteObserver.Operation;
import com.careerform.formanalysis.application.port.FieldMappingResolver;
import com.careerform.formanalysis.domain.companypolicy.ExecutionPolicy;
import com.careerform.formanalysis.api.dto.request.FieldsAnalysisRequest;
import com.careerform.formanalysis.api.dto.request.PreparationAnalysisRequest;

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
            boolean greeting = policy == null ? found.greetingCandidate() : policy.greeting();
            return reported(new FieldRoute(found.kind(), null), policy, greeting);
        }
        FieldRoute route = new FieldRoute(
            RouteKind.ADAPTER, CompanyResolverFactory.fieldResolver(policy), policy.greeting(), executionPolicy(policy, request));
        return reported(route, policy, policy.greeting());
    }

    public GenericRouteKind routeGeneric(String host, String pathPattern) {
        LocatedPolicy found = locator.locate(host, pathPattern);
        CompanyFormPolicy policy = found.policy();
        if (policy != null) {
            notifyObserver(Operation.INTERACTION, found.kind(), policy.greeting(), policy);
            return GenericRouteKind.STATIC_POLICY_PRESENT;
        }
        notifyObserver(Operation.INTERACTION, found.kind(), found.greetingCandidate(), null);
        if (found.kind() == RouteKind.GENERIC) {
            return GenericRouteKind.GENERIC;
        }
        return GenericRouteKind.POLICY_UNAVAILABLE;
    }

    /** router가 직접 담는 것은 Hplace 상세 입력 경로뿐이다. 나머지는 FieldsAnalysisService가 ExecutionPolicySource로 채운다. */
    private static ExecutionPolicy executionPolicy(CompanyFormPolicy policy, FieldsAnalysisRequest request) {
        if (policy.hplace() && HplaceApplicantSite.DETAIL_PATH.equals(request.site().pathPattern())) {
            return policy.executionPolicy();
        }
        return null;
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

    public record ActionRoute(RouteKind kind, ActionResolver resolver, boolean greeting) {

        public ActionRoute(RouteKind kind, ActionResolver resolver) {
            this(kind, resolver, false);
        }

        public boolean adapter() {
            return kind == RouteKind.ADAPTER;
        }

        /** 회사 전용 경로면 그 resolver를, 아니면 넘겨받은 범용 resolver를 쓴다. */
        public Optional<ActionResolver> resolverOr(Optional<ActionResolver> generic) {
            return adapter() ? Optional.of(resolver) : generic;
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

        /** 회사 전용 경로면 그 resolver를, 아니면 넘겨받은 범용 resolver를 쓴다. */
        public Optional<FieldMappingResolver> resolverOr(Optional<FieldMappingResolver> generic) {
            return adapter() ? Optional.of(resolver) : generic;
        }
    }
}
