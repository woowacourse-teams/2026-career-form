package com.careerform.formanalysis.adapter;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import com.careerform.formanalysis.adapter.field.application.mapper.FieldsAnalysisMapper;
import com.careerform.formanalysis.policy.application.routing.GreetingDomainEvidence.Decision;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ClassPathResource;

import com.careerform.formanalysis.policy.domain.CompanyFormPolicyFixture;
import com.careerform.formanalysis.common.domain.FieldInteractionPolicy;
import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider.Available;
import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider.NotRegistered;
import com.careerform.formanalysis.common.domain.binding.DerivedBinding;
import com.careerform.formanalysis.common.domain.binding.DerivedRecipe;
import com.careerform.formanalysis.common.domain.binding.DirectBinding;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest;
import com.careerform.formanalysis.adapter.field.api.dto.response.FieldsAnalysisResponse;
import com.careerform.formanalysis.common.domain.decision.AutofillPolicy;
import com.careerform.formanalysis.common.domain.decision.InteractionStatus;
import com.careerform.formanalysis.adapter.field.api.dto.response.FieldsAnalysisResponse.MappingStatus;
import com.careerform.formanalysis.adapter.field.api.dto.response.FieldsAnalysisResponse.MatchType;
import com.careerform.formanalysis.adapter.field.api.dto.response.FieldsAnalysisResponse.MatchedFieldAnalysis;
import com.careerform.formanalysis.adapter.field.api.dto.response.FieldsAnalysisResponse.NoMatchFieldAnalysis;
import com.careerform.formanalysis.common.domain.decision.ReasonCode;
import com.careerform.formanalysis.common.domain.decision.WriteCommand;
import com.careerform.formanalysis.adapter.field.api.dto.response.FieldsAnalysisResponse.WritePlan;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest;
import com.careerform.formanalysis.adapter.preparation.api.dto.response.PreparationAnalysisResponse;
import com.careerform.formanalysis.adapter.field.application.service.FieldsAnalysisService;
import com.careerform.formanalysis.policy.application.routing.FormAnalysisRouter;
import com.careerform.formanalysis.adapter.preparation.application.service.PreparationAnalysisService;
import com.careerform.formanalysis.policy.application.routing.TestRouters;

import tools.jackson.databind.ObjectMapper;

@DisplayName("Greeting 준비 응답에서 필드 분석까지의 서비스 통합")
class GreetingAnalysisIntegrationTest {

    @ParameterizedTest
    @ValueSource(strings = {
        "kakaomobility.career.greetinghr.com",
        "career.hyundai-autoever.com"
    })
    @DisplayName("기존 요청으로 준비와 필드 매핑을 각각 검증한다")
    void mapsKnownSitesUsingIndependentRequests(String host)
        throws Exception {
        FormAnalysisRouter router = TestRouters.router(
            (candidateHost, path) -> new NotRegistered(),
            (candidateHost, path) -> Decision.POSITIVE,
            () -> new Available(CompanyFormPolicyFixture.greeting())
        );
        PreparationAnalysisService preparationService = new PreparationAnalysisService(router);
        FieldsAnalysisService fieldsService = new FieldsAnalysisService(router, new FieldsAnalysisMapper(new FieldInteractionPolicy(),
                new ProfileFields()), new ProfileFields(),
            (siteHost, sitePath) -> null
        );
        ObjectMapper mapper = new ObjectMapper();
        PreparationAnalysisRequest preparationFixture = mapper.readValue(
            fixture("greeting-preparation-current-v2.json"), PreparationAnalysisRequest.class
        );
        PreparationAnalysisRequest preparationRequest = new PreparationAnalysisRequest(
            2, "synthetic-preparation",
            new PreparationAnalysisRequest.Site(host, "/ko/o/*/apply"),
            preparationFixture.sections()
        );

        PreparationAnalysisResponse preparation = preparationService.analyze(
            preparationRequest
        );

        assertThat(preparation.mode()).isEqualTo(PreparationAnalysisResponse.Mode.ADAPTER);
        assertThat(preparation.analysisStatus())
            .isEqualTo(PreparationAnalysisResponse.AnalysisStatus.COMPLETE);
        assertThat(preparation.preparationPlans()).isEmpty();

        FieldsAnalysisRequest fieldsFixture = mapper.readValue(
            fixture("greeting-fields-current-v2.json"), FieldsAnalysisRequest.class
        );
        FieldsAnalysisRequest fieldsRequest = new FieldsAnalysisRequest(
            2, "synthetic-fields", new FieldsAnalysisRequest.Site(host, "/ko/o/*/apply"),
            fieldsFixture.sections()
        );

        FieldsAnalysisResponse fields = fieldsService.analyze(fieldsRequest);

        assertThat(fields.snapshotId()).isEqualTo("synthetic-fields");
        assertThat(fields.mode()).isEqualTo(FieldsAnalysisResponse.Mode.ADAPTER);
        assertThat(fields.analysisStatus()).isEqualTo(FieldsAnalysisResponse.AnalysisStatus.COMPLETE);
        assertThat(fields.blockCode()).isNull();
        assertThat(fields.fields()).containsExactly(
            new MatchedFieldAnalysis(
                "name", MatchType.MATCH, new DerivedBinding(DerivedRecipe.KOREAN_FULL_NAME),
                AutofillPolicy.ALLOWED, MappingStatus.ADAPTER_VERIFIED, InteractionStatus.READY,
                WritePlan.from(WriteCommand.SET_TEXT)
            ),
            new MatchedFieldAnalysis(
                "phone", MatchType.MATCH, new DirectBinding("contact.contact.phoneNumber"),
                AutofillPolicy.ALLOWED, MappingStatus.ADAPTER_VERIFIED, InteractionStatus.READY,
                WritePlan.from(WriteCommand.SET_TEXT)
            ),
            new NoMatchFieldAnalysis(
                "school-search", MatchType.NO_MATCH, MappingStatus.ADAPTER_VERIFIED,
                InteractionStatus.BLOCKED, List.of(ReasonCode.NO_MATCH)
            )
        );
    }

    private static String fixture(String name) throws Exception {
        return new ClassPathResource("formanalysis/" + name)
            .getContentAsString(StandardCharsets.UTF_8);
    }
}
