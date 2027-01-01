package com.careerform.formanalysis.policy.infrastructure.mongo;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.FieldCandidate;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.Section;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.Site;
import com.careerform.formanalysis.adapter.field.api.dto.response.FieldsAnalysisResponse;
import com.careerform.formanalysis.adapter.field.application.mapper.FieldsAnalysisMapper;
import com.careerform.formanalysis.adapter.field.application.service.FieldsAnalysisService;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest;
import com.careerform.formanalysis.adapter.preparation.api.dto.response.PreparationAnalysisResponse;
import com.careerform.formanalysis.adapter.preparation.application.service.PreparationAnalysisService;
import com.careerform.formanalysis.common.domain.FieldInteractionPolicy;
import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.policy.application.routing.FormAnalysisRouter;
import com.careerform.formanalysis.policy.application.routing.RouteKind;
import com.careerform.formanalysis.policy.application.routing.TestRouters;

/** 삼성 채용 지원서 어학/자격 단계(섹션 {@code samsung-certificate})의 정책. 표 행은 확장이 직접 채워 필드가 없다. */
class SamsungCertificatePolicyTest {
    private static final String HOST = "www.samsungcareers.com";
    private static final String PATH = "/resume/modify";
    private static final String SECTION = "samsung-certificate";

    private final FormAnalysisRouter router = TestRouters.samsungRouter(
        new InCodeSamsungPolicyProvider(new ProfileFields()));

    @Test
    void theCertificateSectionWithoutFieldsStaysWithTheAdapter() {
        FieldsAnalysisResponse response = analyze(request(List.of(section(SECTION, List.of()))));

        assertThat(response.mode()).isEqualTo(FieldsAnalysisResponse.Mode.ADAPTER);
        assertThat(response.fields()).isEmpty();
    }

    @Test
    void theCertificatePreparationNeedsNoAction() {
        PreparationAnalysisRequest request = new PreparationAnalysisRequest(2, "prep",
            new PreparationAnalysisRequest.Site(HOST, PATH),
            List.of(new PreparationAnalysisRequest.Section(SECTION, null, null, List.of(), null)));

        PreparationAnalysisResponse response = new PreparationAnalysisService(router).analyze(request);

        assertThat(response.mode()).isEqualTo(PreparationAnalysisResponse.Mode.ADAPTER);
        assertThat(response.preparationPlans()).isEmpty();
    }

    @Test
    void certificateWithAnotherSamsungSectionUsesTheGenericRoute() {
        List<Section> sections = List.of(section("samsung-career", List.of()), section(SECTION, List.of()));

        assertThat(router.route(request(sections)).kind()).isEqualTo(RouteKind.GENERIC);
    }

    private FieldsAnalysisResponse analyze(FieldsAnalysisRequest request) {
        return new FieldsAnalysisService(router,
            new FieldsAnalysisMapper(new FieldInteractionPolicy(), new ProfileFields()), new ProfileFields(),
            (siteHost, sitePath) -> null).analyze(request);
    }

    private static FieldsAnalysisRequest request(List<Section> sections) {
        return new FieldsAnalysisRequest(2, "fields", new Site(HOST, PATH), sections);
    }

    private static Section section(String id, List<FieldCandidate> fields) {
        return new Section(id, null, null, fields, null);
    }
}
