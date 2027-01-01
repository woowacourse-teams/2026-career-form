package com.careerform.evaluation.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.careerform.evaluation.controller.EvaluationPageController;
import com.careerform.evaluation.controller.EvaluationRunController;
import com.careerform.evaluation.service.EvaluationWorker;
import com.careerform.evaluation.service.RunService;
import com.careerform.formanalysis.generic.field.application.port.FieldObservations;
import com.careerform.formanalysis.generic.field.application.port.FieldPolicies;
import com.careerform.formanalysis.generic.field.application.service.GenericFieldsService;
import com.careerform.formanalysis.policy.infrastructure.mongo.FormAnalysisCompanyMongoRepository;
import com.careerform.quality.controller.review.QualityReviewController;
import com.careerform.quality.repository.review.ReviewStore;
import com.careerform.quality.service.review.ExecutionLedger;
import com.careerform.quality.service.review.PolicyWatch;
import com.careerform.quality.service.review.RecorderQueue;
import com.careerform.quality.service.review.ReviewMetrics;
import com.careerform.quality.service.review.ReviewNotifier;

@SpringBootTest(properties = {
    "spring.mongodb.uri=mongodb://localhost/career-form-test?serverSelectionTimeoutMS=200",
    "career-form.llm.enabled=false",
    "management.health.mongodb.enabled=false",
    "career-form.evaluation.enabled=true",
    "career-form.quality.enabled=false"
})
@AutoConfigureMockMvc
@MockitoBean(name = "startupPolicySeeder", types = org.springframework.boot.ApplicationRunner.class)
@MockitoBean(name = "hplaceFormPolicySeeder", types = org.springframework.boot.ApplicationRunner.class)
@DisplayName("평가는 켰지만 품질 비밀번호 보호가 꺼진 애플리케이션 컨텍스트")
class EvaluationWithoutQualityContextTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ApplicationContext context;
    @MockitoBean private FormAnalysisCompanyMongoRepository companies;

    @Test
    @DisplayName("비밀번호 보호 없이는 평가 API, 화면, 실행·작업자를 열지 않는다")
    void exposesNothingWithoutQualityProtection() throws Exception {
        mockMvc.perform(get("/api/v1/evaluations/runs")).andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/evaluations/runs").contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isNotFound());
        assertThat(context.getBeansOfType(RunService.class)).isEmpty();
        assertThat(context.getBeansOfType(EvaluationWorker.class)).isEmpty();
        assertThat(context.getBeansOfType(EvaluationRunController.class)).isEmpty();
        assertThat(context.getBeansOfType(EvaluationPageController.class)).isEmpty();
    }

    @Test
    @DisplayName("quality를 끈 환경에는 정책 사본도 관측 기록기도 없고 칸 매칭 서비스는 그대로 뜬다")
    void hasNoPolicyCopyOrRecorderWithoutQuality() {
        assertThat(context.getBeansOfType(FieldPolicies.class)).isEmpty();
        assertThat(context.getBeansOfType(FieldObservations.class)).isEmpty();
        assertThat(context.getBeansOfType(ReviewStore.class)).isEmpty();
        assertThat(context.getBeansOfType(RecorderQueue.class)).isEmpty();
        assertThat(context.getBeansOfType(PolicyWatch.class)).isEmpty();
        assertThat(context.getBeansOfType(ExecutionLedger.class)).isEmpty();
        assertThat(context.getBeansOfType(ReviewNotifier.class)).isEmpty();
        assertThat(context.getBeansOfType(ReviewMetrics.class)).isEmpty();
        assertThat(context.getBeansOfType(QualityReviewController.class)).isEmpty();
        assertThat(context.getBeansOfType(GenericFieldsService.class)).hasSize(1);
    }
}
