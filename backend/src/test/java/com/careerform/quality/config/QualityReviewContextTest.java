package com.careerform.quality.config;

import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.request;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.section;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.text;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.careerform.formanalysis.common.domain.SectionCategories;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.generic.field.application.port.FieldPolicies;
import com.careerform.formanalysis.generic.field.domain.signature.FieldSignatures;
import com.careerform.formanalysis.generic.field.domain.signature.SiteKey;
import com.careerform.formanalysis.generic.field.domain.sitepolicy.Decision;
import com.careerform.quality.controller.QualityReportingController;
import com.careerform.quality.controller.review.QualityReviewController;
import com.careerform.quality.domain.review.PolicyField;
import com.careerform.quality.domain.review.ReviewAnswer;
import com.careerform.quality.domain.review.SitePolicy;
import com.careerform.quality.repository.review.InMemoryReviewStore;
import com.careerform.quality.repository.review.ReviewStore;
import com.careerform.quality.service.review.ExecutionLedger;
import com.careerform.quality.service.review.PolicyCopy;
import com.careerform.quality.service.review.ReviewMetrics;

import io.micrometer.core.instrument.MeterRegistry;

@SpringBootTest(properties = {
    "spring.mongodb.uri=mongodb://localhost/career-form-test?serverSelectionTimeoutMS=200",
    "career-form.llm.enabled=false",
    "management.health.mongodb.enabled=false",
    "career-form.quality.enabled=true",
    "career-form.quality.password-hash=pbkdf2-sha256$600000$cXVhbGl0eS10ZXN0LXNhbHQ="
        + "$/lpJNQ22MGBxyHPYyp6YAZCUPj5Wxy6qAUnA421bHCk=",
    "career-form.quality.review.refresh-ms=100",
    "career-form.quality.review.no-policy-hosts=Shared.Example.Test, other-shared.example.test"
})
@AutoConfigureMockMvc
@MockitoBean(name = "startupPolicySeeder", types = ApplicationRunner.class)
@MockitoBean(name = "hplaceFormPolicySeeder", types = ApplicationRunner.class)
@Import(QualityReviewContextTest.Fakes.class)
@DisplayName("quality가 켜진 환경의 정책 사본")
class QualityReviewContextTest {

    private static final String HOST = "careers.example.test";
    private static final GenericFieldsRequest REQUEST = request(
        section("career", "경력", "CAREER", text("company", "회사명")));

    private static final String LOGIN = "Basic " + Base64.getEncoder()
        .encodeToString("quality:synthetic-only".getBytes(StandardCharsets.UTF_8));

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ApplicationContext context;

    @Autowired
    private PolicyCopy copy;

    @Autowired
    private FieldPolicies policies;

    @Autowired
    private ReviewStore store;

    @Autowired
    private MeterRegistry meters;

    @Autowired
    private SectionCategories categories;

    @TestConfiguration(proxyBeanMethods = false)
    static class Fakes {

        @Bean
        @Primary
        ReviewStore memoryReviewStore() {
            return new InMemoryReviewStore();
        }
    }

    @Test
    @DisplayName("칸 매칭이 읽는 정책은 시간을 재는 정책 사본이고 시작할 때 저장소에서 올라와 있다")
    void copyIsLoadedAtStartup() {
        long before = meters.get(ReviewMetrics.LOOKUP).timer().count();

        assertThat(policies.lookUp(REQUEST).recordable()).isEqualTo(copy.lookUp(REQUEST).recordable()).isTrue();

        assertThat(meters.get(ReviewMetrics.LOOKUP).timer().count()).isEqualTo(before + 1);
        assertThat(copy.loaded()).isTrue();
    }

    @Test
    @DisplayName("검토 흐름 지표 여섯 가지가 기존 지표 수집 경로에 나온다")
    void reviewMetersAreRegistered() {
        assertThat(List.of(ReviewMetrics.LOOKUP, ReviewMetrics.COPY_POLICIES, ReviewMetrics.COPY_FIELDS,
            ReviewMetrics.QUEUE_DROPPED, ReviewMetrics.WRITE_DROPPED, ReviewMetrics.SECTIONS_SKIPPED,
            ReviewMetrics.WATCH_CALLS)).allSatisfy(name -> assertThat(meters.find(name).meter()).isNotNull());
    }

    @Test
    @DisplayName("저장소에 생긴 정책을 주기 갱신이 올린다")
    void scheduledRefreshLoadsNewPolicy() {
        String signature = new FieldSignatures(categories).of(REQUEST).get("company");
        store.insert(SitePolicy.decide(SiteKey.of(HOST).siteId(), HOST, 1, "2030-01-03", List.of(
            PolicyField.decided(signature, Decision.APPROVED, "회사명", "경력", "CAREER", "TEXT",
                ReviewAnswer.of("careers.career.companyName", null, null), 0.9,
                ReviewAnswer.of("careers.career.companyName", null, null)))));

        await().atMost(Duration.ofSeconds(5))
            .untilAsserted(() -> assertThat(policies.lookUp(REQUEST).decisionOf("company")).isPresent());
    }

    @Test
    @DisplayName("검토 API가 조립되고 기존 quality 로그인 뒤에 놓인다")
    void reviewApiIsAssembledBehindLogin() throws Exception {
        assertThat(context.getBeansOfType(QualityReviewController.class)).hasSize(1);

        mockMvc.perform(get("/api/v1/quality/review/summary")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/quality/review/summary").header("Authorization", LOGIN))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.policyShare.days").value(7));
    }

    @Test
    @DisplayName("검토 페이지 주소가 열리고 페이지 파일로 넘어간다")
    void reviewPageIsServed() throws Exception {
        mockMvc.perform(get("/quality/review/")).andExpect(status().isOk())
            .andExpect(forwardedUrl("/quality/review/index.html"));
        mockMvc.perform(get("/quality/review")).andExpect(status().isOk())
            .andExpect(forwardedUrl("/quality/review/index.html"));
    }

    @Test
    @DisplayName("실행 결과 보고 수신이 실행 대응표와 함께 조립된다")
    void executionReportsAreAssembledWithTheLedger() {
        assertThat(context.getBeansOfType(ExecutionLedger.class)).hasSize(1);
        assertThat(context.getBeansOfType(QualityReportingController.class)).hasSize(1);
    }

    @Test
    @DisplayName("설정에 적은 host는 대소문자와 공백에 상관없이 정책을 쓰지 않는다")
    void configuredHostsDoNotUsePolicy() {
        assertThat(copy.usesPolicy("shared.example.test")).isFalse();
        assertThat(copy.usesPolicy("other-shared.example.test")).isFalse();
        assertThat(copy.usesPolicy(HOST)).isTrue();
    }
}
