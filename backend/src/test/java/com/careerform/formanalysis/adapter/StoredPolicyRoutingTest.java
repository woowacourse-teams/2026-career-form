package com.careerform.formanalysis.adapter;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import com.careerform.formanalysis.common.domain.match.Match;
import com.careerform.formanalysis.common.domain.match.NoMatch;
import com.careerform.formanalysis.common.domain.binding.DerivedBinding;
import com.careerform.formanalysis.common.domain.binding.DerivedRecipe;
import com.careerform.formanalysis.common.domain.binding.DirectBinding;
import com.careerform.formanalysis.policy.application.routing.GreetingDomainEvidence.Decision;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import com.careerform.formanalysis.policy.domain.CompanyFormPolicyFixture;
import com.careerform.formanalysis.policy.application.routing.RouteKind;
import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider.Available;
import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider.NotRegistered;
import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider.Unavailable;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest;
import com.careerform.formanalysis.policy.application.routing.FormAnalysisRouter;
import com.careerform.formanalysis.adapter.preparation.application.service.PreparationAnalysisService;
import com.careerform.formanalysis.policy.application.routing.TestRouters;

import tools.jackson.databind.ObjectMapper;

@DisplayName("저장 정책 기반 지원서 분석 route")
class StoredPolicyRoutingTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    @DisplayName("미등록 회사는 generic route로 보낸다")
    void routesAnUnregisteredCompanyToGeneric() throws Exception {
        FormAnalysisRouter router = TestRouters.router(
            (host, path) -> new NotRegistered()
        );

        assertThat(router.route(preparation("sk-preparation-current-v2.json")).kind())
            .isEqualTo(RouteKind.GENERIC);
        assertThat(router.route(fields("sk-fields-current-v2.json")).kind())
            .isEqualTo(RouteKind.GENERIC);
    }

    @Test
    @DisplayName("활성 정책과 fingerprint가 맞으면 adapter route로 보낸다")
    void routesAVerifiedActivePolicyToAdapter() throws Exception {
        FormAnalysisRouter router = TestRouters.router(
            (host, path) -> new Available(CompanyFormPolicyFixture.sk())
        );

        assertThat(router.route(preparation("sk-preparation-current-v2.json")).kind())
            .isEqualTo(RouteKind.ADAPTER);
        assertThat(router.route(fields("sk-fields-current-v2.json")).kind())
            .isEqualTo(RouteKind.ADAPTER);
    }

    @Test
    @DisplayName("등록 회사의 구조 불일치와 정책 조회 실패를 구분한다")
    void distinguishesMismatchFromUnavailablePolicy() throws Exception {
        FormAnalysisRouter available = TestRouters.router(
            (host, path) -> new Available(CompanyFormPolicyFixture.sk())
        );
        FormAnalysisRouter unavailable = TestRouters.router(
            (host, path) -> new Unavailable()
        );

        assertThat(available.route(preparation(
            "sk-preparation-structure-mismatch-v2.json"
        )).kind()).isEqualTo(RouteKind.STRUCTURE_MISMATCH);
        assertThat(available.route(fields(
            "sk-fields-structure-mismatch-v2.json"
        )).kind()).isEqualTo(RouteKind.STRUCTURE_MISMATCH);
        assertThat(unavailable.route(preparation(
            "sk-preparation-current-v2.json"
        )).kind()).isEqualTo(RouteKind.POLICY_UNAVAILABLE);
        assertThat(unavailable.route(fields(
            "sk-fields-current-v2.json"
        )).kind()).isEqualTo(RouteKind.POLICY_UNAVAILABLE);
    }

    @Test
    @DisplayName("기존 회사가 먼저 적용되고, Greeting 연결 증거가 없으면 범용으로 유지한다")
    void preservesCompanyPriorityAndNoEvidenceGenericFallback() throws Exception {
        FormAnalysisRouter company = TestRouters.router(
            (host, path) -> new Available(CompanyFormPolicyFixture.sk()),
            (host, path) -> { throw new AssertionError("existing company must win"); },
            () -> { throw new AssertionError("registered company must win"); }
        );
        assertThat(company.route(preparation("sk-preparation-current-v2.json")).kind())
            .isEqualTo(RouteKind.ADAPTER);

        FormAnalysisRouter noEvidence = TestRouters.router(
            (host, path) -> new NotRegistered(),
            (host, path) -> Decision.NO_POSITIVE_EVIDENCE,
            () -> { throw new AssertionError("no positive evidence"); }
        );
        assertThat(noEvidence.route(preparation("sk-preparation-current-v2.json")).kind())
            .isEqualTo(RouteKind.GENERIC);
    }

    @Test
    @DisplayName("두 도메인의 Greeting 정책은 action 없이 준비하고 정확한 필드만 정적으로 분류한다")
    void routesVerifiedGreetingPolicyWithIndependentFieldFingerprint() throws Exception {
        FormAnalysisRouter router = TestRouters.router(
            (host, path) -> new NotRegistered(),
            (host, path) -> Decision.POSITIVE,
            () -> new Available(CompanyFormPolicyFixture.greeting())
        );

        var preparation = preparation("greeting-preparation-current-v2.json");
        var fixtureFields = fields("greeting-fields-current-v2.json");
        var fields = new FieldsAnalysisRequest(
            fixtureFields.schemaVersion(), fixtureFields.snapshotId(),
            fixtureFields.site(), fixtureFields.sections()
        );
        assertThat(router.route(preparation).kind()).isEqualTo(RouteKind.ADAPTER);
        PreparationAnalysisService preparationService = new PreparationAnalysisService(router);
        var supported = preparationService.analyze(preparation);
        assertThat(supported.preparationPlans()).isEmpty();
        assertThat(router.route(fields).kind()).isEqualTo(RouteKind.ADAPTER);
        assertThat(router.route(fields).resolver().resolve(fields).results())
            .containsExactly(
                Match.of("name",
                    new DerivedBinding(
                        DerivedRecipe.KOREAN_FULL_NAME)),
                Match.of("phone",
                    new DirectBinding("contact.contact.phoneNumber")),
                new NoMatch("school-search")
            );

        var changed = new FieldsAnalysisRequest(
            fields.schemaVersion(), fields.snapshotId(), fields.site(),
            java.util.List.of(new FieldsAnalysisRequest.Section(
                "section-root", null, null,
                java.util.List.of(fields.sections().getFirst().fields().getFirst()), null
            ))
        );
        assertThat(router.route(changed).kind()).isEqualTo(RouteKind.STRUCTURE_MISMATCH);

        var duplicate = new FieldsAnalysisRequest(
            fields.schemaVersion(), fields.snapshotId(), fields.site(),
            java.util.List.of(new FieldsAnalysisRequest.Section(
                "section-root", null, null,
                java.util.List.of(
                    fields.sections().getFirst().fields().getFirst(),
                    fields.sections().getFirst().fields().getFirst(),
                    fields.sections().getFirst().fields().get(1)
                ), null
            ))
        );
        assertThat(router.route(duplicate).kind()).isEqualTo(RouteKind.STRUCTURE_MISMATCH);
    }

    private PreparationAnalysisRequest preparation(String name) throws Exception {
        return objectMapper.readValue(fixture(name), PreparationAnalysisRequest.class);
    }

    private FieldsAnalysisRequest fields(String name) throws Exception {
        return objectMapper.readValue(fixture(name), FieldsAnalysisRequest.class);
    }

    private static String fixture(String name) throws Exception {
        return new ClassPathResource("formanalysis/" + name)
            .getContentAsString(StandardCharsets.UTF_8);
    }
}
