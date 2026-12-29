package com.careerform.formanalysis.policy.infrastructure.mongo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

import tools.jackson.databind.ObjectMapper;

import com.careerform.formanalysis.policy.infrastructure.mongo.FormAnalysisCompanyDocument;
import com.careerform.formanalysis.policy.infrastructure.mongo.FormAnalysisPolicyDocument;
import com.careerform.formanalysis.policy.infrastructure.mongo.FormAnalysisCompanyMongoRepository;
import com.careerform.formanalysis.policy.infrastructure.mongo.FormAnalysisPolicyMongoRepository;
import com.careerform.formanalysis.policy.infrastructure.mongo.MongoCompanyFormPolicyProvider;
import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.ActionKind;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.ActionRule;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.ActionStructure;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.FieldRule;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.FieldStructure;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.FieldsFingerprint;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.PreparationFingerprint;
import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider.Available;
import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider.NotRegistered;
import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider.Unavailable;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest;

@DisplayName("MongoDB 회사별 지원서 정책 조회")
class MongoCompanyFormPolicyProviderTest {

    private FormAnalysisCompanyMongoRepository companies;
    private FormAnalysisPolicyMongoRepository policies;
    private MongoCompanyFormPolicyProvider provider;

    @BeforeEach
    void setUp() {
        companies = mock(FormAnalysisCompanyMongoRepository.class);
        policies = mock(FormAnalysisPolicyMongoRepository.class);
        provider = new MongoCompanyFormPolicyProvider(
            companies,
            policies,
            new ProfileFields()
        );
    }

    @Test
    @DisplayName("등록되지 않은 host와 등록 host의 다른 path를 구분한다")
    void reportsAnUnregisteredSite() {
        when(companies.findByHost("unknown.example")).thenReturn(Optional.empty());

        assertThat(provider.find("unknown.example", "/application/*"))
            .isInstanceOf(NotRegistered.class);

        when(companies.findByHost("www.skcareers.com"))
            .thenReturn(Optional.of(company()));

        assertThat(provider.find("www.skcareers.com", "/Other/Page/*").getClass().getSimpleName())
            .isEqualTo("RegisteredPathMismatch");
    }

    @Test
    @DisplayName("등록 host의 다른 경로는 공유 Hplace·Greeting 조회 없이 범용 경로를 유지한다")
    void keepsRegisteredOtherPathsGenericWithoutSharedPolicies() {
        var router = com.careerform.formanalysis.policy.application.routing.TestRouters.router(provider,
            (host, path) -> { throw new AssertionError("shared Greeting lookup"); },
            () -> { throw new AssertionError("Greeting policy lookup"); },
            () -> { throw new AssertionError("Hplace policy lookup"); });
        for (String host : List.of("www.skcareers.com", "talent.hyundai.com", "jobs.greetinghr.com")) {
            when(companies.findByHost(host)).thenReturn(Optional.of(new FormAnalysisCompanyDocument("synthetic", "synthetic", host, List.of("/registered/"), 2)));
            String path = "/mrs2/applicant/resume/writeResume";
            assertThat(router.routeGeneric(host, path)).isEqualTo(com.careerform.formanalysis.policy.application.routing.GenericRouteKind.GENERIC);
            assertThat(router.route(new FieldsAnalysisRequest(2, "synthetic", new FieldsAnalysisRequest.Site(host, path), List.of())).kind())
                .isEqualTo(com.careerform.formanalysis.policy.application.routing.RouteKind.GENERIC);
            assertThat(router.route(new PreparationAnalysisRequest(2, "synthetic", new PreparationAnalysisRequest.Site(host, path), List.of())).kind())
                .isEqualTo(com.careerform.formanalysis.policy.application.routing.RouteKind.GENERIC);
        }
    }

    @Test
    void rejectsDocumentsForAnotherHostBeforeRegisteredRouting() {
        when(companies.findByHost("other.example")).thenReturn(Optional.of(company()));
        for(String path:List.of("/Recruit/Apply/example","/other"))
            assertThat(provider.find("other.example",path)).isInstanceOf(Unavailable.class);
    }

    @Test
    void neverRoutesRegisteredSupplierHostsToGenericOnPathMismatch() {
        var router = com.careerform.formanalysis.policy.application.routing.TestRouters.router(provider,
            (host, path) -> { throw new AssertionError("shared Greeting lookup"); },
            () -> { throw new AssertionError("Greeting policy lookup"); },
            () -> { throw new AssertionError("Hplace policy lookup"); });
        for(String host:List.of("synthetic.recruiter.co.kr","synthetic.recruiter.im")) {
            when(companies.findByHost(host)).thenReturn(Optional.of(new FormAnalysisCompanyDocument("synthetic","synthetic",host,List.of("/registered/"),2)));
            for(String path:List.of("/mrs2/applicant/resume/other","/outside")) {
                assertThat(router.routeGeneric(host,path)).isEqualTo(com.careerform.formanalysis.policy.application.routing.GenericRouteKind.POLICY_UNAVAILABLE);
                assertThat(router.route(new FieldsAnalysisRequest(2,"synthetic",new FieldsAnalysisRequest.Site(host,path),List.of())).kind()).isEqualTo(com.careerform.formanalysis.policy.application.routing.RouteKind.POLICY_UNAVAILABLE);
                assertThat(router.route(new PreparationAnalysisRequest(2,"synthetic",new PreparationAnalysisRequest.Site(host,path),List.of())).kind()).isEqualTo(com.careerform.formanalysis.policy.application.routing.RouteKind.POLICY_UNAVAILABLE);
            }
        }
    }

    @Test
    @DisplayName("정규화한 host와 path로 회사의 활성 정책 버전을 조회한다")
    void loadsTheActivePolicyForTheRegisteredSite() {
        when(companies.findByHost("www.skcareers.com"))
            .thenReturn(Optional.of(company()));
        when(policies.findByCompanyKeyAndVersion("sk", 2))
            .thenReturn(Optional.of(policy(2, "contact.contact.email")));

        Object result = provider.find(
            "WWW.SKCAREERS.COM.",
            "/Recruit/Apply/{postingId}"
        );

        assertThat(result).isInstanceOfSatisfying(Available.class, available -> {
            assertThat(available.policy().companyKey()).isEqualTo("sk");
            assertThat(available.policy().version()).isEqualTo(2);
            assertThat(available.policy().fieldRules().getFirst().profileFieldKey())
                .isEqualTo("contact.contact.email");
            assertThat(available.policy().fieldRules().getFirst().requiredDomName())
                .isNull();
        });
    }

    @Test
    @DisplayName("DOM name이 없던 기존 저장 field rule은 null 제약으로 역직렬화한다")
    void readsLegacyFieldRuleWithoutDomNameDiscriminator() throws Exception {
        FieldRule rule = new ObjectMapper().readValue("""
            {
              "structuralName": "applicant-email",
              "element": "input",
              "control": "text",
              "valueBinding": {
                "type": "DIRECT",
                "profileFieldKey": "contact.contact.email"
              },
              "allowReadonlyWrite": false
            }
            """, FieldRule.class);

        assertThat(rule.requiredDomName()).isNull();
        assertThat(rule.profileFieldKey()).isEqualTo("contact.contact.email");
    }

    @Test
    @DisplayName("MongoDB 조회 실패는 정책 사용 불가로 닫는다")
    void blocksWhenMongoDbLookupFails() {
        when(companies.findByHost("www.skcareers.com"))
            .thenThrow(new DataAccessResourceFailureException("synthetic-db-failure"));

        assertThat(provider.find(
            "www.skcareers.com",
            "/Recruit/Apply/{postingId}"
        )).isInstanceOf(Unavailable.class);
    }

    @Test
    @DisplayName("활성 버전 문서가 없으면 정책 사용 불가로 닫는다")
    void blocksWhenTheActivePolicyDocumentIsMissing() {
        when(companies.findByHost("www.skcareers.com"))
            .thenReturn(Optional.of(company()));
        when(policies.findByCompanyKeyAndVersion("sk", 2))
            .thenReturn(Optional.empty());

        assertThat(provider.find(
            "www.skcareers.com",
            "/Recruit/Apply/{postingId}"
        )).isInstanceOf(Unavailable.class);
    }

    @Test
    @DisplayName("유효하지 않은 활성 정책 문서는 정책 사용 불가로 닫는다")
    void blocksAnInvalidActivePolicyDocument() {
        when(companies.findByHost("www.skcareers.com"))
            .thenReturn(Optional.of(company()));
        when(policies.findByCompanyKeyAndVersion("sk", 2))
            .thenReturn(Optional.of(policy(2, "invalid.profile.field")));

        assertThat(provider.find(
            "www.skcareers.com",
            "/Recruit/Apply/{postingId}"
        )).isInstanceOf(Unavailable.class);
    }

    private static FormAnalysisCompanyDocument company() {
        return new FormAnalysisCompanyDocument(
            "form-analysis-company:sk",
            "sk",
            "www.skcareers.com",
            List.of("/Recruit/Apply/"),
            2
        );
    }

    private static FormAnalysisPolicyDocument policy(
        long version,
        String profileFieldKey
    ) {
        return new FormAnalysisPolicyDocument(
            "form-analysis-policy:sk:" + version,
            "sk",
            version,
            new PreparationFingerprint(
                Set.of("section-profile", "section-detail"),
                List.of(new ActionStructure(
                    "detail-toggle",
                    PreparationAnalysisRequest.FormElement.BUTTON,
                    PreparationAnalysisRequest.FormControl.BUTTON
                ))
            ),
            new FieldsFingerprint(
                Set.of("section-profile"),
                List.of(new FieldStructure(
                    "applicant-email",
                    FieldsAnalysisRequest.FormElement.INPUT,
                    FieldsAnalysisRequest.FormControl.TEXT
                ))
            ),
            List.of(new ActionRule(
                "detail-toggle",
                ActionKind.REVEAL,
                "section-detail"
            )),
            List.of(new FieldRule(
                "applicant-email",
                FieldsAnalysisRequest.FormElement.INPUT,
                FieldsAnalysisRequest.FormControl.TEXT,
                profileFieldKey
            ))
        );
    }
}
