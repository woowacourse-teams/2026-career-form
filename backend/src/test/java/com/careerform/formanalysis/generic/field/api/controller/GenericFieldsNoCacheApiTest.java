package com.careerform.formanalysis.generic.field.api.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.careerform.ai.jev.JevClient;
import com.careerform.formanalysis.generic.GenericFieldsJevHttp;

import io.micrometer.core.instrument.MeterRegistry;
import tools.jackson.databind.JsonNode;

@SpringBootTest(properties = {
    "spring.mongodb.uri=mongodb://localhost/career-form-test",
    "career-form.analysis.enabled=true",
    "career-form.analysis.provider=jev",
    "career-form.analysis.jev.api-key=synthetic-test-key",
    "career-form.analysis.jev.data-policy-reviewed=true"
})
@AutoConfigureMockMvc
@Import(GenericFieldsApiTest.SyntheticPolicyConfiguration.class)
@DisplayName("범용 칸 분석 API는 섹션 답을 저장해 두지 않는다")
class GenericFieldsNoCacheApiTest {

    private static final String COMPANY = "careers.career.companyName";
    private static final String CACHE_METRIC = "career.form.analysis.section.cache";
    private static final String CACHE_SETTING = "career-form.analysis.jev.section-cache.";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JevClient jevClient;

    @Autowired
    private MeterRegistry registry;

    @Autowired
    private Environment environment;

    @Autowired
    private ApplicationContext context;

    private GenericFieldsJevHttp http;

    @BeforeEach
    void captureJevHttp() {
        http = new GenericFieldsJevHttp();
        GenericFieldsJevHttp.install(jevClient, http);
    }

    @Test
    @DisplayName("같은 요청을 두 번 보내면 두 번 모두 공급자를 부른다")
    void sameRequestAsksProviderEveryTime() throws Exception {
        http.respond(call -> GenericFieldsJevHttp.answers(call, Map.of("field_0", COMPANY), 0.91));

        JsonNode first = analyze("snapshot-first");
        JsonNode second = analyze("snapshot-second");

        assertThat(http.calls()).hasSize(2);
        assertThat(first.path("diagnostics").path("jevCalls").asInt()).isEqualTo(1);
        assertThat(second.path("diagnostics").path("jevCalls").asInt()).isEqualTo(1);
        assertThat(second.path("fields").get(0).path("profileFieldKey").asString()).isEqualTo(COMPANY);
    }

    @Test
    @DisplayName("섹션 답 캐시의 설정, 지표, 빈이 없다")
    void cacheSettingMetricAndBeanAreGone() {
        assertThat(environment.containsProperty(CACHE_SETTING + "enabled")).isFalse();
        assertThat(environment.containsProperty(CACHE_SETTING + "max-sections")).isFalse();
        assertThat(environment.containsProperty(CACHE_SETTING + "ttl")).isFalse();
        assertThat(registry.find(CACHE_METRIC).counters()).isEmpty();
        assertThat(context.getBeanDefinitionNames()).noneMatch(name -> name.toLowerCase().contains("answercache"));
    }

    private JsonNode analyze(String snapshotId) throws Exception {
        Map<String, Object> company = new LinkedHashMap<>();
        company.put("candidateId", "cand-1");
        company.put("element", "input");
        company.put("control", "text");
        company.put("visibility", "visible");
        company.put("displayName", "회사명");
        Map<String, Object> section = new LinkedHashMap<>();
        section.put("sectionId", "career-1");
        section.put("displayName", "경력");
        section.put("category", "CAREER");
        section.put("fields", List.of(company));
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("schemaVersion", 2);
        request.put("snapshotId", snapshotId);
        request.put("site", Map.of("host", "no-cache.example.test", "pathPattern", "/apply"));
        request.put("sections", List.of(section));
        String body = mockMvc.perform(post("/api/v1/generic/fields/analyze")
                .contentType(MediaType.APPLICATION_JSON)
                .content(GenericFieldsJevHttp.JSON.writeValueAsString(request)))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        return GenericFieldsJevHttp.JSON.readTree(body);
    }
}
