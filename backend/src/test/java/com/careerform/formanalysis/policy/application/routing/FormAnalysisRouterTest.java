package com.careerform.formanalysis.policy.application.routing;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import com.careerform.formanalysis.policy.application.routing.GenericRouteKind;
import com.careerform.formanalysis.policy.application.routing.RouteKind;
import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider;

class FormAnalysisRouterTest {
    @Test
    void registrationWithoutItsSharedPolicyCannotUseGenericAnalysis() {
        var router = TestRouters.router((host, path) -> new CompanyFormPolicyProvider.NotRegistered());
        assertThat(router.routeGeneric("ahnlab.recruiter.co.kr", "/app/applicant/registResume"))
            .isEqualTo(GenericRouteKind.POLICY_UNAVAILABLE);
    }
    @ParameterizedTest
    @ValueSource(strings = {"/app/applicant/login", "/app/applicant/writeResume", "/app/applicant/registResume/"})
    void otherApplicantPagesStayClosed(String path) {
        var router = TestRouters.router((host, route) -> new CompanyFormPolicyProvider.NotRegistered());
        assertThat(router.routeGeneric("ahnlab.recruiter.co.kr", path))
            .isEqualTo(GenericRouteKind.POLICY_UNAVAILABLE);
    }

    @Test
    void resumeFormStaysClosedWithoutTheV1Policy() {
        var router = TestRouters.router((host, route) -> new CompanyFormPolicyProvider.NotRegistered());
        assertThat(router.routeGeneric("ahnlab.recruiter.co.kr", "/v1/applicant/resume-form/*"))
            .isEqualTo(GenericRouteKind.POLICY_UNAVAILABLE);
        assertThat(router.route(resumeForm("hplace-v1-basic")).kind()).isEqualTo(RouteKind.POLICY_UNAVAILABLE);
    }

    @Test
    void resumeFormWithTheV1PolicyRoutesOnlyTheV1SectionToTheAdapter() {
        var router = TestRouters.router((host, route) -> new CompanyFormPolicyProvider.NotRegistered(),
            (host, route) -> com.careerform.formanalysis.policy.application.routing.GreetingDomainEvidence.Decision.NO_POSITIVE_EVIDENCE,
            CompanyFormPolicyProvider.Unavailable::new,
            new com.careerform.formanalysis.policy.infrastructure.mongo.MongoHplacePolicyProvider(
                org.mockito.Mockito.mock(com.careerform.formanalysis.policy.infrastructure.mongo.FormAnalysisPolicyMongoRepository.class),
                new ProfileFields(), 4));
        assertThat(router.routeGeneric("ahnlab.recruiter.co.kr", "/v1/applicant/resume-form/*"))
            .isEqualTo(GenericRouteKind.STATIC_POLICY_PRESENT);
        assertThat(router.route(resumeForm("hplace-detail-basic")).kind()).isEqualTo(RouteKind.STRUCTURE_MISMATCH);
        assertThat(router.route(resumeForm("hplace-v1-basic")).kind()).isEqualTo(RouteKind.ADAPTER);
    }

    private static com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest resumeForm(String section) {
        String name = section.equals("hplace-v1-basic") ? "hplace.v1.birthday" : "hplace.detail.birthday";
        return new com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest(2, "fields",
            new com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.Site("ahnlab.recruiter.co.kr", "/v1/applicant/resume-form/*"),
            java.util.List.of(new com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.Section(section, null, null, java.util.List.of(
                new com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.FieldCandidate("birthday",
                    com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.FormElement.INPUT,
                    com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.FormControl.TEXT,
                    com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.Visibility.VISIBLE,
                    null, name, name, null, null, null, null, null)), null)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"recruiter.co.kr", "evil.ahnlab.recruiter.co.kr", "ahnlab.recruiter.co.kr.evil.test", "ahnlab.recruiter.co.kr:443", "-bad.recruiter.im"})
    void doesNotClassifySpoofedHosts(String host) {
        var router = TestRouters.router((candidate, path) -> new CompanyFormPolicyProvider.NotRegistered());
        assertThat(router.routeGeneric(host, "/app/applicant/registResume"))
            .isEqualTo(GenericRouteKind.GENERIC);
    }

    @Test
    void publicHomeRetainsItsExistingRoute() {
        var router = TestRouters.router((host, path) -> new CompanyFormPolicyProvider.NotRegistered());
        assertThat(router.routeGeneric("ahnlab.recruiter.co.kr", "/career/jobs/*"))
            .isEqualTo(GenericRouteKind.GENERIC);
    }
}
