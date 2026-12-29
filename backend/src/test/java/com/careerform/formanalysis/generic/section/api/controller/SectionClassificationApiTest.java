package com.careerform.formanalysis.generic.section.api.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.lang.reflect.Field;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import com.careerform.formanalysis.policy.domain.CompanyFormPolicyFixture;
import com.careerform.formanalysis.common.domain.SectionCategories;
import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider;
import com.careerform.formanalysis.policy.application.routing.GreetingDomainEvidence;
import com.careerform.ai.jev.JevClient;
import com.careerform.ai.jev.JevTransport;

@SpringBootTest(properties = {
    "spring.mongodb.uri=mongodb://localhost/career-form-test",
    "career-form.analysis.enabled=true",
    "career-form.analysis.provider=jev",
    "career-form.analysis.jev.api-key=synthetic-test-key",
    "career-form.analysis.jev.data-policy-reviewed=true"
})
@AutoConfigureMockMvc
@Import(SectionClassificationApiTest.SyntheticPolicyConfiguration.class)
@DisplayName("범용 섹션 분류 API")
class SectionClassificationApiTest {

    private static final String SYNTHETIC_PROFILE_VALUE = "SYNTHETIC_PRIVATE_8421";
    private static final String SYNTHETIC_CURRENT_VALUE = "SYNTHETIC_CURRENT_5513";
    private static final String STATIC_HOST = "static-policy.example.test";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JevClient jevClient;

    @Autowired
    private SectionCategories categories;

    private CapturingTransport http;

    @BeforeEach
    void captureJevHttp() throws Exception {
        http = new CapturingTransport();
        Field field = JevClient.class.getDeclaredField("transport");
        field.setAccessible(true);
        field.set(jevClient, http);
    }

    @Test
    @DisplayName("JEV answer 결과를 섹션별 범주와 확신도로 돌려주고 공급자 요청에는 값과 개수를 보내지 않는다")
    void classifiesThroughAnswerWithoutSendingValues() throws Exception {
        http.reply(200, providerResponse(Map.of(
            "section_0", answer("EDUCATION", 0.55, 1.0),
            "section_1", answer("LANGUAGE", 0.9, 0.97))));

        mockMvc.perform(post("/api/v1/generic/sections/classify")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestJson("example.test")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("COMPLETE"))
            .andExpect(jsonPath("$.snapshotId").value("synthetic-snapshot"))
            .andExpect(jsonPath("$.sections.length()").value(2))
            .andExpect(jsonPath("$.sections[0].sectionId").value("edu-block"))
            .andExpect(jsonPath("$.sections[0].category").value("EDUCATION"))
            .andExpect(jsonPath("$.sections[0].confidence").value(0.55))
            .andExpect(jsonPath("$.sections[1].sectionId").value("lang-block"))
            .andExpect(jsonPath("$.sections[1].category").value("LANGUAGE"));

        assertThat(http.bodies()).hasSize(1);
        String body = http.bodies().getFirst();
        assertThat(body).doesNotContain(SYNTHETIC_PROFILE_VALUE, SYNTHETIC_CURRENT_VALUE,
            "profileItemCount", "currentValue", "\"value\"", "edu-block", "lang-block");
        var sent = JSON.readTree(body);
        assertThat(sent.path("questions").propertyNames()).containsExactly("section_0", "section_1");
        assertThat(sent.path("questions").path("section_0").path("criteria").propertyNames())
            .containsExactlyInAnyOrderElementsOf(categories.names());
        assertThat(sent.path("questions").path("section_0").path("instructions").asString())
            .contains("other people", "PROJECT", "overseas", "award");
        assertThat(sent.path("state").path("sections").path("section_0").path("labels").toString())
            .contains("school name");
    }

    @Test
    @DisplayName("정적 정책 host 요청은 JEV를 호출하지 않고 STATIC_POLICY_PRESENT를 반환한다")
    void staticPolicyHostDoesNotCallJev() throws Exception {
        mockMvc.perform(post("/api/v1/generic/sections/classify")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestJson(STATIC_HOST)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("STATIC_POLICY_PRESENT"))
            .andExpect(jsonPath("$.sections.length()").value(0));

        assertThat(http.bodies()).isEmpty();
    }

    @Test
    @DisplayName("다시 보내지 않는 JEV 실패(401)는 한 번만 묻고 섹션별 ABSTAIN으로 응답한다")
    void nonRetryableProviderFailureAbstainsEachSectionAfterOneCall() throws Exception {
        http.reply(401, "{}");

        mockMvc.perform(post("/api/v1/generic/sections/classify")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestJson("example.test")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("COMPLETE"))
            .andExpect(jsonPath("$.sections[0].category").value("ABSTAIN"))
            .andExpect(jsonPath("$.sections[1].category").value("ABSTAIN"));

        assertThat(http.bodies()).hasSize(1);
    }

    @Test
    @DisplayName("토큰 한도 초과는 질문을 반으로 나눠 다시 묻고, 끝내 넘는 섹션만 ABSTAIN으로 응답한다")
    void tokenLimitSplitsQuestionsAndAbstainsOnlySectionsStillOverLimit() throws Exception {
        http.reply(400, "{\"error_type\":\"max_tokens_exceeded\"}");

        mockMvc.perform(post("/api/v1/generic/sections/classify")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestJson("example.test")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("COMPLETE"))
            .andExpect(jsonPath("$.sections[0].category").value("ABSTAIN"))
            .andExpect(jsonPath("$.sections[1].category").value("ABSTAIN"));

        List<String> bodies = http.bodies();
        assertThat(bodies).hasSize(3);
        assertSingleQuestionWithAllSections(bodies.get(1), "section_0");
        assertSingleQuestionWithAllSections(bodies.get(2), "section_1");
    }

    @Test
    @DisplayName("토큰 한도 초과 뒤 나눠 물은 질문에 답이 오면 섹션마다 그 범주로 응답한다")
    void tokenLimitSplitAnswersClassifyEachSection() throws Exception {
        http.replyNext(400, "{\"error_type\":\"max_tokens_exceeded\"}");
        http.replyNext(200, providerResponse(Map.of("section_0", answer("EDUCATION", 0.55, 1.0))));
        http.replyNext(200, providerResponse(Map.of("section_1", answer("LANGUAGE", 0.9, 0.97))));

        mockMvc.perform(post("/api/v1/generic/sections/classify")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestJson("example.test")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("COMPLETE"))
            .andExpect(jsonPath("$.sections[0].category").value("EDUCATION"))
            .andExpect(jsonPath("$.sections[1].category").value("LANGUAGE"));

        List<String> bodies = http.bodies();
        assertThat(bodies).hasSize(3);
        assertSingleQuestionWithAllSections(bodies.get(1), "section_0");
        assertSingleQuestionWithAllSections(bodies.get(2), "section_1");
    }

    @Test
    @DisplayName("값 필드 없이 구조가 잘못된 요청은 400으로 거부한다")
    void rejectsMalformedStructure() throws Exception {
        mockMvc.perform(post("/api/v1/generic/sections/classify")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"schemaVersion\":1,\"snapshotId\":\"synthetic-snapshot\","
                    + "\"site\":{\"host\":\"example.test\",\"pathPattern\":\"/apply\"},\"sections\":[]}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        assertThat(http.bodies()).isEmpty();
    }

    @Test
    @DisplayName("프로필 값, 현재 입력값, 항목 개수 필드를 담은 요청은 400으로 거부하고 JEV를 호출하지 않는다")
    void rejectsValueFieldsAtTheBoundary() throws Exception {
        mockMvc.perform(post("/api/v1/generic/sections/classify")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestJson("example.test", true)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        assertThat(http.bodies()).isEmpty();
    }

    /** 나눠 보낸 요청은 질문 하나만 담고 state에는 두 섹션을 모두 담는다. */
    private static void assertSingleQuestionWithAllSections(String body, String questionId) {
        JsonNode sent = JSON.readTree(body);
        assertThat(sent.path("questions").propertyNames()).containsExactly(questionId);
        assertThat(sent.path("state").path("sections").propertyNames()).containsExactly("section_0", "section_1");
    }

    private String requestJson(String host) {
        return requestJson(host, false);
    }

    private String requestJson(String host, boolean withValues) {
        var education = new LinkedHashMap<String, Object>();
        education.put("sectionId", "edu-block");
        education.put("title", "학력 " + SYNTHETIC_PROFILE_VALUE);
        education.put("labels", List.of("학교명", "주전공명 " + SYNTHETIC_PROFILE_VALUE));
        education.put("controlKinds", List.of("TEXT", "SELECT"));
        education.put("repeated", true);
        if (withValues) {
            education.put("value", SYNTHETIC_PROFILE_VALUE);
            education.put("currentValue", SYNTHETIC_CURRENT_VALUE);
        }
        var language = new LinkedHashMap<String, Object>();
        language.put("sectionId", "lang-block");
        language.put("parentSectionId", "edu-block");
        language.put("labels", List.of("외국어", "시험명", "등급"));
        language.put("controlKinds", List.of("TEXT"));
        language.put("repeated", false);
        var request = new LinkedHashMap<String, Object>();
        request.put("schemaVersion", 1);
        request.put("snapshotId", "synthetic-snapshot");
        request.put("site", Map.of("host", host, "pathPattern", "/apply"));
        if (withValues) {
            request.put("profileItemCount", 7);
        }
        request.put("sections", List.of(education, language));
        return JSON.writeValueAsString(request);
    }

    private Map<String, Object> answer(String choice, double confidence, double total) {
        Map<String, Double> probabilities = new LinkedHashMap<>();
        categories.names().forEach(name -> probabilities.put(name, 0.0));
        probabilities.put(choice, total - 0.05);
        probabilities.put("ABSTAIN", 0.05);
        return Map.of("type", "choice", "choice", choice, "confidence", confidence,
            "probabilities", probabilities);
    }

    private static String providerResponse(Map<String, Object> answers) {
        return JSON.writeValueAsString(Map.of("model", "jev-test", "answers", answers,
            "usage", Map.of("input_tokens", 11, "output_tokens", 3)));
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class SyntheticPolicyConfiguration {
        @Bean
        @Primary
        CompanyFormPolicyProvider syntheticCompanyFormPolicyProvider() {
            return (host, path) -> STATIC_HOST.equals(host)
                ? new CompanyFormPolicyProvider.Available(CompanyFormPolicyFixture.sk())
                : new CompanyFormPolicyProvider.NotRegistered();
        }

        @Bean
        @Primary
        GreetingDomainEvidence syntheticGreetingDomainEvidence() {
            return (host, path) -> GreetingDomainEvidence.Decision.NO_POSITIVE_EVIDENCE;
        }
    }

    private static final class CapturingTransport implements JevTransport {
        private final List<String> bodies = new ArrayList<>();
        private final Deque<Reply> queued = new ArrayDeque<>();
        private int status = 503;
        private String reply = "{}";

        void reply(int status, String reply) {
            this.status = status;
            this.reply = reply;
        }

        /** 호출 순서대로 한 번씩 쓸 응답을 쌓는다. 다 쓰면 {@link #reply}의 기본 응답을 쓴다. */
        void replyNext(int status, String reply) {
            queued.add(Reply.of(status, reply));
        }

        List<String> bodies() {
            return bodies;
        }

        @Override
        public Reply send(String body) {
            bodies.add(body);
            Reply next = queued.poll();
            return next != null ? next : Reply.of(status, reply);
        }
    }
}
