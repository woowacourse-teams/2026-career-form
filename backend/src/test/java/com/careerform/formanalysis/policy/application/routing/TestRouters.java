package com.careerform.formanalysis.policy.application.routing;

import java.util.Optional;

import com.careerform.formanalysis.policy.application.routing.CompanyPolicyLocator;
import com.careerform.formanalysis.policy.application.routing.FormAnalysisRouter;
import com.careerform.formanalysis.policy.application.routing.AnalysisRouteObserver;
import com.careerform.formanalysis.policy.application.port.CareerlinkPolicyProvider;
import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider;
import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider.NotRegistered;
import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider.Unavailable;
import com.careerform.formanalysis.policy.application.routing.GreetingDomainEvidence;
import com.careerform.formanalysis.policy.application.port.GreetingPolicyProvider;
import com.careerform.formanalysis.policy.application.port.HplacePolicyProvider;
import com.careerform.formanalysis.policy.application.port.LottePolicyProvider;
import com.careerform.formanalysis.policy.application.port.SamsungPolicyProvider;

/** 테스트에서 필요한 협력 객체만 넘겨 router를 만든다. 나머지는 사용 불가나 없음이다. */
public final class TestRouters {

    private TestRouters() {
    }

    public static FormAnalysisRouter router(CompanyFormPolicyProvider policyProvider) {
        return router(policyProvider, (host, path) -> GreetingDomainEvidence.Decision.NO_POSITIVE_EVIDENCE,
            Unavailable::new);
    }

    public static FormAnalysisRouter router(
        CompanyFormPolicyProvider policyProvider,
        GreetingDomainEvidence greetingDomainEvidence,
        GreetingPolicyProvider greetingPolicyProvider
    ) {
        return router(policyProvider, greetingDomainEvidence, greetingPolicyProvider,
            Unavailable::new, Optional.empty());
    }

    public static FormAnalysisRouter router(
        CompanyFormPolicyProvider policyProvider,
        GreetingDomainEvidence greetingDomainEvidence,
        GreetingPolicyProvider greetingPolicyProvider,
        HplacePolicyProvider hplacePolicyProvider
    ) {
        return router(policyProvider, greetingDomainEvidence, greetingPolicyProvider,
            hplacePolicyProvider, Optional.empty());
    }

    public static FormAnalysisRouter router(
        CompanyFormPolicyProvider policyProvider,
        GreetingDomainEvidence greetingDomainEvidence,
        GreetingPolicyProvider greetingPolicyProvider,
        Optional<AnalysisRouteObserver> observer
    ) {
        return router(policyProvider, greetingDomainEvidence, greetingPolicyProvider,
            Unavailable::new, observer);
    }

    public static FormAnalysisRouter router(
        CompanyFormPolicyProvider policyProvider,
        GreetingDomainEvidence greetingDomainEvidence,
        GreetingPolicyProvider greetingPolicyProvider,
        HplacePolicyProvider hplacePolicyProvider,
        Optional<AnalysisRouteObserver> observer
    ) {
        CompanyPolicyLocator locator = new CompanyPolicyLocator(
            policyProvider, greetingDomainEvidence, greetingPolicyProvider, hplacePolicyProvider, Unavailable::new,
            Unavailable::new, Unavailable::new);
        return new FormAnalysisRouter(locator, observer);
    }

    public static FormAnalysisRouter router(
        CompanyFormPolicyProvider policyProvider,
        GreetingDomainEvidence greetingDomainEvidence,
        GreetingPolicyProvider greetingPolicyProvider,
        HplacePolicyProvider hplacePolicyProvider,
        LottePolicyProvider lottePolicyProvider
    ) {
        CompanyPolicyLocator locator = new CompanyPolicyLocator(
            policyProvider, greetingDomainEvidence, greetingPolicyProvider, hplacePolicyProvider, lottePolicyProvider,
            Unavailable::new, Unavailable::new);
        return new FormAnalysisRouter(locator, Optional.empty());
    }

    public static FormAnalysisRouter careerlinkRouter(CareerlinkPolicyProvider careerlinkPolicyProvider) {
        CompanyPolicyLocator locator = new CompanyPolicyLocator((host, path) -> new NotRegistered(),
            (host, path) -> GreetingDomainEvidence.Decision.NO_POSITIVE_EVIDENCE, Unavailable::new, Unavailable::new,
            Unavailable::new, careerlinkPolicyProvider, Unavailable::new);
        return new FormAnalysisRouter(locator, Optional.empty());
    }

    public static FormAnalysisRouter samsungRouter(SamsungPolicyProvider samsungPolicyProvider) {
        CompanyPolicyLocator locator = new CompanyPolicyLocator((host, path) -> new NotRegistered(),
            (host, path) -> GreetingDomainEvidence.Decision.NO_POSITIVE_EVIDENCE, Unavailable::new, Unavailable::new,
            Unavailable::new, Unavailable::new, samsungPolicyProvider);
        return new FormAnalysisRouter(locator, Optional.empty());
    }
}
