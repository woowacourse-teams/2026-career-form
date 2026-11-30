package com.careerform.formanalysis.application;

import java.util.Locale;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.application.policy.CompanyFormPolicy;
import com.careerform.formanalysis.application.policy.GreetingActionResolver;
import com.careerform.formanalysis.application.policy.GreetingFieldMappingResolver;
import com.careerform.formanalysis.application.policy.GreetingFormFingerprint;
import com.careerform.formanalysis.application.policy.HplaceApplicantSite;
import com.careerform.formanalysis.application.policy.HplaceFormFingerprint;
import com.careerform.formanalysis.application.policy.StoredPolicyActionResolver;
import com.careerform.formanalysis.application.policy.StoredPolicyFieldMappingResolver;
import com.careerform.formanalysis.application.policy.StoredPolicyFingerprint;
import com.careerform.formanalysis.application.port.ActionResolver;
import com.careerform.formanalysis.application.port.AnalysisRouteObserver;
import com.careerform.formanalysis.application.port.AnalysisRouteObserver.Operation;
import com.careerform.formanalysis.application.port.CompanyFormPolicyProvider;
import com.careerform.formanalysis.application.port.CompanyFormPolicyProvider.Available;
import com.careerform.formanalysis.application.port.CompanyFormPolicyProvider.LookupResult;
import com.careerform.formanalysis.application.port.CompanyFormPolicyProvider.NotRegistered;
import com.careerform.formanalysis.application.port.CompanyFormPolicyProvider.RegisteredPathMismatch;
import com.careerform.formanalysis.application.port.CompanyFormPolicyProvider.Unavailable;
import com.careerform.formanalysis.application.port.FieldMappingResolver;
import com.careerform.formanalysis.application.port.GreetingDomainEvidence;
import com.careerform.formanalysis.application.port.GreetingPolicyProvider;
import com.careerform.formanalysis.application.port.HplacePolicyProvider;
import com.careerform.formanalysis.dto.ExecutionPolicy;
import com.careerform.formanalysis.dto.FieldsAnalysisRequest;
import com.careerform.formanalysis.dto.PreparationAnalysisRequest;

@Component
@RequiredArgsConstructor
public final class FormAnalysisRouter {

    private static final Logger log = LoggerFactory.getLogger(FormAnalysisRouter.class);

    private final CompanyFormPolicyProvider policyProvider;
    private final GreetingDomainEvidence greetingDomainEvidence;
    private final GreetingPolicyProvider greetingPolicyProvider;
    private final HplacePolicyProvider hplacePolicyProvider;
    private final Optional<AnalysisRouteObserver> observer;
    private final HplaceFormFingerprint hplaceFingerprint = new HplaceFormFingerprint();
    private final StoredPolicyFingerprint fingerprint = new StoredPolicyFingerprint();
    private final GreetingFormFingerprint greetingFingerprint = new GreetingFormFingerprint();

    public ActionRoute route(PreparationAnalysisRequest request) {
        Located located = locate(request.site().host(), request.site().pathPattern());
        CompanyFormPolicy policy = located.policy();
        if (policy == null) {
            return observed(new ActionRoute(located.kind(), null, located.greetingCandidate()), null);
        }
        if (!matches(policy, request)) {
            return observed(
                new ActionRoute(RouteKind.STRUCTURE_MISMATCH, null, located.greetingCandidate()), policy);
        }
        return observed(new ActionRoute(RouteKind.ADAPTER, actionResolver(policy), isGreeting(policy)), policy);
    }

    public FieldRoute route(FieldsAnalysisRequest request) {
        Located located = locate(request.site().host(), request.site().pathPattern());
        CompanyFormPolicy policy = located.policy();
        if (policy == null) {
            return observed(new FieldRoute(located.kind(), null), null, located.greetingCandidate());
        }
        boolean greeting = isGreeting(policy);
        if (!matches(policy, request)) {
            return observed(new FieldRoute(RouteKind.STRUCTURE_MISMATCH, null), policy, greeting);
        }
        FieldRoute route = new FieldRoute(
            RouteKind.ADAPTER, fieldResolver(policy), greeting, executionPolicy(policy, request));
        return observed(route, policy, greeting);
    }

    public GenericRouteKind routeGeneric(String host, String pathPattern) {
        Located located = locate(host, pathPattern);
        CompanyFormPolicy policy = located.policy();
        if (policy != null) {
            observe(Operation.INTERACTION, located.kind(), isGreeting(policy), policy);
            return GenericRouteKind.STATIC_POLICY_PRESENT;
        }
        observe(Operation.INTERACTION, located.kind(), located.greetingCandidate(), null);
        if (located.kind() == RouteKind.GENERIC) {
            return GenericRouteKind.GENERIC;
        }
        return GenericRouteKind.POLICY_UNAVAILABLE;
    }

    /** 세 경로가 함께 쓰는 정책 조회. 회사 정책이 없으면 공용 플랫폼 정책을 찾는다. */
    private Located locate(String host, String pathPattern) {
        LookupResult lookup = policyProvider.find(host, pathPattern);
        if (lookup instanceof RegisteredPathMismatch mismatch) {
            return Located.without(registeredMismatchKind(mismatch, host), false);
        }
        boolean greetingCandidate = false;
        if (lookup instanceof NotRegistered) {
            lookup = sharedLookup(host, pathPattern);
            if (lookup instanceof NotRegistered) {
                return Located.without(RouteKind.GENERIC, false);
            }
            greetingCandidate = !isHplaceApplicant(host, pathPattern);
        }
        if (lookup instanceof Available available) {
            return new Located(RouteKind.ADAPTER, available.policy(), greetingCandidate);
        }
        return Located.without(RouteKind.POLICY_UNAVAILABLE, greetingCandidate);
    }

    private static RouteKind registeredMismatchKind(RegisteredPathMismatch mismatch, String host) {
        String normalized = host == null ? "" : host.toLowerCase(Locale.ROOT).replaceFirst("\\.$", "");
        boolean sameHost = !normalized.isBlank() && normalized.equals(mismatch.registeredHost());
        if (sameHost && !HplaceApplicantSite.supplierHost(host)) {
            return RouteKind.GENERIC;
        }
        return RouteKind.POLICY_UNAVAILABLE;
    }

    private LookupResult sharedLookup(String host, String pathPattern) {
        if (isHplaceApplicant(host, pathPattern)) {
            return hplaceLookup(pathPattern);
        }
        return greetingLookup(host, pathPattern);
    }

    private LookupResult hplaceLookup(String pathPattern) {
        if (HplaceApplicantSite.V1_RESUME_FORM_PATH.equals(pathPattern)) {
            return availableOnly(hplacePolicyProvider.findV1ResumeForm());
        }
        if (!"/app/applicant/registResume".equals(pathPattern)
            && !"/mrs2/applicant/resume/writeResume".equals(pathPattern)) {
            return Unavailable.of();
        }
        return availableOnly(hplacePolicyProvider.find());
    }

    private static LookupResult availableOnly(LookupResult lookup) {
        return lookup instanceof Available ? lookup : Unavailable.of();
    }

    private LookupResult greetingLookup(String host, String pathPattern) {
        return switch (greetingDomainEvidence.classify(host, pathPattern)) {
            case POSITIVE -> greetingPolicyProvider.find();
            case NO_POSITIVE_EVIDENCE -> new NotRegistered();
            case RETRYABLE_FAILURE -> Unavailable.of();
        };
    }

    private boolean matches(CompanyFormPolicy policy, PreparationAnalysisRequest request) {
        if (isHplace(policy)) {
            return hplaceFingerprint.matches(policy, request);
        }
        return fingerprint.matches(policy, request);
    }

    private boolean matches(CompanyFormPolicy policy, FieldsAnalysisRequest request) {
        if (isHplace(policy)) {
            return hplaceFingerprint.matches(policy, request);
        }
        if (isGreeting(policy)) {
            return greetingFingerprint.matches(request);
        }
        return fingerprint.matches(policy, request);
    }

    private static ActionResolver actionResolver(CompanyFormPolicy policy) {
        if (isGreeting(policy)) {
            return new GreetingActionResolver();
        }
        return new StoredPolicyActionResolver(policy);
    }

    private static FieldMappingResolver fieldResolver(CompanyFormPolicy policy) {
        if (isGreeting(policy)) {
            return new GreetingFieldMappingResolver(policy);
        }
        return new StoredPolicyFieldMappingResolver(policy, isHplace(policy));
    }

    /** 실행 정책은 Hplace 상세 입력 경로에만 내려준다. */
    private static ExecutionPolicy executionPolicy(CompanyFormPolicy policy, FieldsAnalysisRequest request) {
        if (isHplace(policy) && HplaceApplicantSite.DETAIL_PATH.equals(request.site().pathPattern())) {
            return policy.executionPolicy();
        }
        return null;
    }

    private static boolean isGreeting(CompanyFormPolicy policy) {
        return "greeting".equals(policy.companyKey());
    }

    private static boolean isHplace(CompanyFormPolicy policy) {
        return "hplace".equals(policy.companyKey());
    }

    private static boolean isHplaceApplicant(String host, String pathPattern) {
        return HplaceApplicantSite.matches(host, pathPattern);
    }

    private ActionRoute observed(ActionRoute route, CompanyFormPolicy policy) {
        boolean greeting = route.greeting() || (policy != null && isGreeting(policy));
        observe(Operation.PREPARATION, route.kind(), greeting, policy);
        return route;
    }

    private FieldRoute observed(FieldRoute route, CompanyFormPolicy policy, boolean greeting) {
        observe(Operation.FIELDS, route.kind(), greeting, policy);
        return route;
    }

    private void observe(Operation operation, RouteKind kind, boolean greeting, CompanyFormPolicy policy) {
        try {
            observer.ifPresent(value -> value.selected(AnalysisRouteObserver.Decision.of(
                operation, kind, greeting, policy == null ? null : policy.companyKey(),
                policy == null ? null : policy.version())));
        } catch (RuntimeException exception) {
            log.warn("QUALITY_ROUTE_OBSERVATION_UNAVAILABLE operation={}", operation);
        }
    }

    public enum RouteKind {
        GENERIC,
        ADAPTER,
        STRUCTURE_MISMATCH,
        POLICY_UNAVAILABLE
    }

    public enum GenericRouteKind {
        GENERIC,
        STATIC_POLICY_PRESENT,
        POLICY_UNAVAILABLE
    }

    public record ActionRoute(RouteKind kind, ActionResolver resolver, boolean greeting) {

        public ActionRoute(RouteKind kind, ActionResolver resolver) {
            this(kind, resolver, false);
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
    }

    /** 정책 조회 결과. 쓸 수 있는 정책이 없으면 policy가 null이고 kind가 그 이유다. */
    private record Located(RouteKind kind, CompanyFormPolicy policy, boolean greetingCandidate) {

        static Located without(RouteKind kind, boolean greetingCandidate) {
            return new Located(kind, null, greetingCandidate);
        }
    }
}
