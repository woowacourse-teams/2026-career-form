package com.careerform.quality;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import com.careerform.formanalysis.policy.application.routing.FormAnalysisRouter;
import com.careerform.formanalysis.policy.application.routing.GenericRouteKind;
import com.careerform.formanalysis.policy.application.routing.RouteKind;
import com.careerform.formanalysis.policy.application.routing.TestRouters;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicyFixture;
import com.careerform.formanalysis.policy.application.routing.AnalysisRouteObserver;
import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider;
import com.careerform.formanalysis.policy.application.routing.GreetingDomainEvidence;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest;
import com.careerform.quality.service.QualityScope;

import tools.jackson.databind.ObjectMapper;

@DisplayName("실제 선택한 분석 경로의 품질 관측")
class QualityRoutingTest {

    @Test
    @DisplayName("정적 정책과 Greeting 공통 정책을 실제 router 결과에서 구분한다")
    void recordsStaticAndGreetingWithPolicyVersion() throws Exception {
        try (var scope = QualityScope.open()) {
            var router = router((host, path) -> new CompanyFormPolicyProvider.Available(CompanyFormPolicyFixture.sk()),
                GreetingDomainEvidence.Decision.NO_POSITIVE_EVIDENCE);
            assertThat(router.route(request("sk-fields-current-v2.json")).kind())
                .isEqualTo(RouteKind.ADAPTER);
            var decision = scope.decision().orElseThrow();
            assertThat(decision.greeting()).isFalse();
            assertThat(decision.companyKey()).isEqualTo("sk");
            assertThat(decision.policyVersion()).isEqualTo(3L);
        }
        try (var scope = QualityScope.open()) {
            var router = router((host, path) -> new CompanyFormPolicyProvider.NotRegistered(),
                GreetingDomainEvidence.Decision.POSITIVE);
            assertThat(router.route(request("greeting-fields-current-v2.json")).kind())
                .isEqualTo(RouteKind.ADAPTER);
            assertThat(scope.decision().orElseThrow().greeting()).isTrue();
            assertThat(scope.decision().orElseThrow().companyKey()).isEqualTo("greeting");
        }
    }

    @Test
    @DisplayName("범용 경로와 구조 불일치를 혼동하지 않는다")
    void recordsGenericAndBlockedWithoutFallback() throws Exception {
        try (var scope = QualityScope.open()) {
            var generic = router((host, path) -> new CompanyFormPolicyProvider.NotRegistered(),
                GreetingDomainEvidence.Decision.NO_POSITIVE_EVIDENCE);
            generic.route(request("sk-fields-current-v2.json"));
            assertThat(scope.decision().orElseThrow().kind()).isEqualTo(RouteKind.GENERIC);
            assertThat(scope.decision().orElseThrow().policyVersion()).isNull();
        }
        try (var scope = QualityScope.open()) {
            var registered = router((host, path) -> new CompanyFormPolicyProvider.Available(CompanyFormPolicyFixture.sk()),
                GreetingDomainEvidence.Decision.NO_POSITIVE_EVIDENCE);
            var routed = registered.route(request("sk-fields-structure-mismatch-v2.json"));
            assertThat(routed.kind()).isEqualTo(RouteKind.STRUCTURE_MISMATCH);
            assertThat(scope.decision().orElseThrow().kind()).isEqualTo(routed.kind());
        }
        assertThat(QualityScope.current()).isEmpty();
    }

    @Test
    @DisplayName("품질 관측 실패가 기존 route 선택을 변경하지 않는다")
    void ignoresObserverFailureAndRestoresNestedScope() throws Exception {
        var router = TestRouters.router((host, path) -> new CompanyFormPolicyProvider.NotRegistered(),
            (host, path) -> GreetingDomainEvidence.Decision.NO_POSITIVE_EVIDENCE,
            CompanyFormPolicyProvider.Unavailable::new,
            Optional.of((AnalysisRouteObserver) decision -> { throw new IllegalStateException("synthetic-only"); }));

        assertThat(router.route(request("sk-fields-current-v2.json")).kind())
            .isEqualTo(RouteKind.GENERIC);
        try (var outer = QualityScope.open()) {
            router((host, path) -> new CompanyFormPolicyProvider.NotRegistered(),
                GreetingDomainEvidence.Decision.NO_POSITIVE_EVIDENCE).route(request("sk-fields-current-v2.json"));
            var prior = outer.decision();
            try (var inner = QualityScope.open()) {
                assertThat(inner.decision()).isEmpty();
            }
            assertThat(QualityScope.current().orElseThrow().decision()).isEqualTo(prior);
        }
    }

    @Test
    void preservesGreetingEvidenceWhenInteractionPolicyIsUnavailable() {
        var router = TestRouters.router((host, path) -> new CompanyFormPolicyProvider.NotRegistered(),
            (host, path) -> GreetingDomainEvidence.Decision.POSITIVE, CompanyFormPolicyProvider.Unavailable::new,
            Optional.of((AnalysisRouteObserver) QualityScope::record));
        try (var scope = QualityScope.open()) {
            assertThat(router.routeGeneric("sample.career.greetinghr.com", "/apply"))
                .isEqualTo(GenericRouteKind.POLICY_UNAVAILABLE);
            assertThat(scope.decision().orElseThrow().greeting()).isTrue();
        }
    }

    private FormAnalysisRouter router(CompanyFormPolicyProvider policies, GreetingDomainEvidence.Decision evidence) {
        return TestRouters.router(policies, (host, path) -> evidence,
            () -> new CompanyFormPolicyProvider.Available(CompanyFormPolicyFixture.greeting()),
            Optional.of((AnalysisRouteObserver) QualityScope::record));
    }

    private FieldsAnalysisRequest request(String fixture) throws Exception {
        try (var input = new ClassPathResource("formanalysis/" + fixture).getInputStream()) {
            return new ObjectMapper().readValue(input, FieldsAnalysisRequest.class);
        }
    }
}
