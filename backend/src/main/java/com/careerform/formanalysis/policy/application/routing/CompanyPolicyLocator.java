package com.careerform.formanalysis.policy.application.routing;

import java.util.Locale;
import java.util.function.Predicate;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.policy.application.port.CareerlinkPolicyProvider;
import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider.Available;
import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider.LookupResult;
import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider.NotRegistered;
import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider.RegisteredPathMismatch;
import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider.Unavailable;
import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider;
import com.careerform.formanalysis.policy.application.port.GreetingPolicyProvider;
import com.careerform.formanalysis.policy.application.port.HplacePolicyProvider;
import com.careerform.formanalysis.policy.application.port.LottePolicyProvider;
import com.careerform.formanalysis.policy.application.port.SamsungPolicyProvider;
import com.careerform.formanalysis.policy.domain.CareerlinkApplicantSite;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy;
import com.careerform.formanalysis.policy.domain.HplaceApplicantSite;
import com.careerform.formanalysis.policy.domain.LotteApplicantSite;
import com.careerform.formanalysis.policy.domain.SamsungApplicantSite;

/** 사이트에 적용할 회사 정책을 찾는다. 회사 정책이 없으면 공용 플랫폼 정책을 본다. */
@Component
@RequiredArgsConstructor
public final class CompanyPolicyLocator {

    private final CompanyFormPolicyProvider policyProvider;
    private final GreetingDomainEvidence greetingDomainEvidence;
    private final GreetingPolicyProvider greetingPolicyProvider;
    private final HplacePolicyProvider hplacePolicyProvider;
    private final LottePolicyProvider lottePolicyProvider;
    private final CareerlinkPolicyProvider careerlinkPolicyProvider;
    private final SamsungPolicyProvider samsungPolicyProvider;

    /** 세 경로가 함께 쓰는 정책 조회. 회사 정책이 없으면 공용 플랫폼 정책을 찾는다. */
    public LocatedPolicy locate(String host, String pathPattern) {
        LookupResult lookup = policyProvider.find(host, pathPattern);
        if (lookup instanceof RegisteredPathMismatch mismatch) {
            return LocatedPolicy.without(registeredMismatchKind(mismatch, host), false);
        }
        boolean greetingCandidate = false;
        if (lookup instanceof NotRegistered) {
            lookup = sharedLookup(host, pathPattern);
            if (lookup instanceof NotRegistered) {
                return LocatedPolicy.without(RouteKind.GENERIC, false);
            }
            greetingCandidate = greetingLookupApplies(host, pathPattern);
        }
        if (lookup instanceof Available available) {
            return new LocatedPolicy(RouteKind.ADAPTER, available.policy(), greetingCandidate);
        }
        return LocatedPolicy.without(RouteKind.POLICY_UNAVAILABLE, greetingCandidate);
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
        if (LotteApplicantSite.matches(host, pathPattern)) {
            return availableOnly(lottePolicyProvider.find());
        }
        if (CareerlinkApplicantSite.matches(host, pathPattern)) {
            return availableOnly(careerlinkPolicyProvider.find());
        }
        if (SamsungApplicantSite.matches(host, pathPattern)) {
            return availableOnly(samsungPolicyProvider.find());
        }
        return greetingLookup(host, pathPattern);
    }

    private static boolean greetingLookupApplies(String host, String pathPattern) {
        return !isHplaceApplicant(host, pathPattern)
            && !LotteApplicantSite.matches(host, pathPattern)
            && !CareerlinkApplicantSite.matches(host, pathPattern)
            && !SamsungApplicantSite.matches(host, pathPattern);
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

    private static boolean isHplaceApplicant(String host, String pathPattern) {
        return HplaceApplicantSite.matches(host, pathPattern);
    }

    /** 정책 조회 결과. 쓸 수 있는 정책이 없으면 policy가 null이고 kind가 그 이유다. */
    public record LocatedPolicy(RouteKind kind, CompanyFormPolicy policy, boolean greetingCandidate) {

        static LocatedPolicy without(RouteKind kind, boolean greetingCandidate) {
            return new LocatedPolicy(kind, null, greetingCandidate);
        }

        /** 찾은 정책이 있으면 그 정책으로, 없으면 후보 여부로 그리팅인지 본다. */
        boolean greeting() {
            return policy == null ? greetingCandidate : policy.greeting();
        }

        /** 정책이 있는데 화면 구조가 맞지 않으면 STRUCTURE_MISMATCH로, 범용 대체 정책이면 GENERIC으로 바꾼다. */
        LocatedPolicy checkStructure(Predicate<CompanyFormPolicy> matcher) {
            if (policy == null || matcher.test(policy)) {
                return this;
            }
            if (policy.fallsBackToGeneric()) {
                return without(RouteKind.GENERIC, false);
            }
            return new LocatedPolicy(RouteKind.STRUCTURE_MISMATCH, policy, greetingCandidate);
        }
    }
}
