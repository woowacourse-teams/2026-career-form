package com.careerform.quality.controller.review;

import static com.careerform.quality.service.review.ReviewScenario.HOST;
import static com.careerform.quality.service.review.ReviewScenario.SIGNATURE;
import static com.careerform.quality.service.review.ReviewScenario.SITE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Base64;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.careerform.quality.controller.QualityInputErrors;
import com.careerform.quality.filter.QualityApiFilters;
import com.careerform.quality.repository.QualitySessionStore;
import com.careerform.quality.service.QualityAccess;
import com.careerform.quality.service.review.ReviewScenario;

@DisplayName("검토 API")
class QualityReviewApiTest {

    private static final String HASH =
        "pbkdf2-sha256$600000$cXVhbGl0eS10ZXN0LXNhbHQ=$/lpJNQ22MGBxyHPYyp6YAZCUPj5Wxy6qAUnA421bHCk=";
    private static final String LOGIN = "Basic " + Base64.getEncoder()
        .encodeToString("quality:synthetic-only".getBytes(StandardCharsets.UTF_8));
    private static final String SHEET = "/api/v1/quality/review/sheets/" + SITE;
    private static final String DECISION = SHEET + "/decision";
    private static final String DELETION = "/api/v1/quality/review/sites/" + SITE;

    private ReviewScenario scenario = ReviewScenario.loaded().ripen();
    private MockMvc mvc = mvc(scenario);

    @AfterEach
    void close() {
        scenario.close();
    }

    @Test
    @DisplayName("quality 로그인 없이 부르면 모두 401이고 아무것도 바뀌지 않는다")
    void requiresLogin() throws Exception {
        List<MockHttpServletRequestBuilder> calls = List.of(
            get("/api/v1/quality/review/summary"), get("/api/v1/quality/review/sheets"), get(SHEET),
            post(DECISION).contentType(MediaType.APPLICATION_JSON).content("{\"revision\":\"x\",\"excluded\":[]}"),
            get("/api/v1/quality/review/policies"), delete(DELETION));

        for (MockHttpServletRequestBuilder call : calls) {
            // 로그인 실패가 이어지면 필터가 429로 막으므로 호출마다 새로 조립한다.
            mvc(scenario).perform(call).andExpect(status().isUnauthorized());
        }

        assertThat(scenario.store().activeObservation(SITE)).isPresent();
        assertThat(scenario.store().allPolicies()).isEmpty();
    }

    @Test
    @DisplayName("요약, 목록, 한 장을 약속한 이름으로 돌려준다")
    void servesSummaryListAndSheet() throws Exception {
        mvc.perform(get("/api/v1/quality/review/summary").header("Authorization", LOGIN))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.waitingSites").value(1))
            .andExpect(jsonPath("$.policies").value(0))
            .andExpect(jsonPath("$.policyShare.days").value(7))
            .andExpect(jsonPath("$.policyShare.decidedByPolicy").value(0))
            .andExpect(jsonPath("$.policyShare.total").value(18));
        mvc.perform(get("/api/v1/quality/review/sheets").header("Authorization", LOGIN))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.sheets.length()").value(1))
            .andExpect(jsonPath("$.sheets[0].siteId").value(SITE))
            .andExpect(jsonPath("$.sheets[0].host").value(HOST))
            .andExpect(jsonPath("$.sheets[0].link").value("https://" + HOST))
            .andExpect(jsonPath("$.sheets[0].requests").value(3))
            .andExpect(jsonPath("$.sheets[0].days").value(2))
            .andExpect(jsonPath("$.sheets[0].lastRequestedOn").value(scenario.today()))
            .andExpect(jsonPath("$.sheets[0].waitingFields").value(5))
            .andExpect(jsonPath("$.sheets[0].cause").value("NEW_SITE"));
        mvc.perform(get(SHEET).header("Authorization", LOGIN))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.siteId").value(SITE))
            .andExpect(jsonPath("$.link").value("https://" + HOST))
            .andExpect(jsonPath("$.revision").isString())
            .andExpect(jsonPath("$.sections[0].category").value("CAREER"))
            .andExpect(jsonPath("$.sections[0].name").value("경력"))
            .andExpect(jsonPath("$.sections[0].fields[0].signature").value(SIGNATURE.get("company")))
            .andExpect(jsonPath("$.sections[0].fields[0].name").value("회사명"))
            .andExpect(jsonPath("$.sections[0].fields[0].control").value("TEXT"))
            .andExpect(jsonPath("$.sections[0].fields[0].exampleValue").value("테스트상사"))
            .andExpect(jsonPath("$.sections[0].fields[0].profileFieldKey").value("careers.career.companyName"))
            .andExpect(jsonPath("$.sections[0].fields[0].binding").isEmpty())
            .andExpect(jsonPath("$.sections[0].fields[0].inference").isEmpty())
            .andExpect(jsonPath("$.sections[0].fields[0].seen").value(3))
            .andExpect(jsonPath("$.sections[0].fields[0].lowConfidence").value(false))
            .andExpect(jsonPath("$.sections[0].fields[0].sameName").value(false))
            .andExpect(jsonPath("$.sections[0].fields[0].sameAnswer").value(false))
            .andExpect(jsonPath("$.sections[0].fields[0].review").isEmpty())
            .andExpect(jsonPath("$.sections[0].fields[1].lowConfidence").value(true))
            .andExpect(jsonPath("$.sections[1].fields[0].binding").value("NAME:KOREAN_FULL_NAME"))
            .andExpect(jsonPath("$.unfilled[0].signature").value(SIGNATURE.get("position")))
            .andExpect(jsonPath("$.unfilled[0].name").value("직위"))
            .andExpect(jsonPath("$.unfilled[0].control").value("TEXT"))
            .andExpect(jsonPath("$.unfilled[0].seen").value(3));
    }

    @Test
    @DisplayName("확인은 결정한 칸 수를 돌려주고 정책 목록에 나온다")
    void confirmsSheet() throws Exception {
        mvc.perform(post(DECISION).header("Authorization", LOGIN).contentType(MediaType.APPLICATION_JSON)
                .content(decision(revision(), SIGNATURE.get("department"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.approved").value(3))
            .andExpect(jsonPath("$.excluded").value(1))
            .andExpect(jsonPath("$.unfilled").value(1));

        mvc.perform(get("/api/v1/quality/review/policies").header("Authorization", LOGIN))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.policies.length()").value(1))
            .andExpect(jsonPath("$.policies[0].siteId").value(SITE))
            .andExpect(jsonPath("$.policies[0].host").value(HOST))
            .andExpect(jsonPath("$.policies[0].link").value("https://" + HOST))
            .andExpect(jsonPath("$.policies[0].approved").value(3))
            .andExpect(jsonPath("$.policies[0].excluded").value(1))
            .andExpect(jsonPath("$.policies[0].unfilled").value(1))
            .andExpect(jsonPath("$.policies[0].decidedOn").value(scenario.today()))
            .andExpect(jsonPath("$.policies[0].lastRequestedOn").value(scenario.today()))
            .andExpect(jsonPath("$.policies[0].skippedAlone").value(0))
            .andExpect(jsonPath("$.policies[0].waitingFields").value(0));
        mvc.perform(get(SHEET).header("Authorization", LOGIN))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.error").value("NO_SHEET"));
    }

    @Test
    @DisplayName("연 장과 내용이 달라졌으면 409, 장에 없는 칸이면 400, 장이 없으면 404다")
    void rejectsStaleUnknownAndMissing() throws Exception {
        mvc.perform(post(DECISION).header("Authorization", LOGIN).contentType(MediaType.APPLICATION_JSON)
                .content(decision("0".repeat(64))))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.error").value("SHEET_CHANGED"));
        mvc.perform(post(DECISION).header("Authorization", LOGIN).contentType(MediaType.APPLICATION_JSON)
                .content(decision(revision(), "f".repeat(64))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.error").value("UNKNOWN_FIELD"));
        mvc.perform(post("/api/v1/quality/review/sheets/" + "0".repeat(32) + "/decision")
                .header("Authorization", LOGIN).contentType(MediaType.APPLICATION_JSON)
                .content(decision(revision())))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.error").value("NO_SHEET"));

        assertThat(scenario.store().allPolicies()).isEmpty();
    }

    @Test
    @DisplayName("형식이 틀린 확인 본문은 400이다")
    void rejectsMalformedDecision() throws Exception {
        for (String body : List.of("{", "{}", "{\"revision\":\"\",\"excluded\":[]}", "{\"revision\":\"x\"}",
            "{\"revision\":\"x\",\"excluded\":[null]}", "{\"revision\":\"x\",\"excluded\":\"all\"}")) {
            mvc.perform(post(DECISION).header("Authorization", LOGIN).contentType(MediaType.APPLICATION_JSON)
                    .content(body))
                .andExpect(status().isBadRequest());
        }

        assertThat(scenario.store().allPolicies()).isEmpty();
    }

    @Test
    @DisplayName("삭제는 204이고 없는 사이트에도 204다")
    void deletesSite() throws Exception {
        mvc.perform(delete(DELETION).header("Authorization", LOGIN))
            .andExpect(status().isNoContent())
            .andExpect(content().string(""));
        mvc.perform(delete(DELETION).header("Authorization", LOGIN)).andExpect(status().isNoContent());

        assertThat(scenario.store().activeObservation(SITE)).isEmpty();
        mvc.perform(get("/api/v1/quality/review/sheets").header("Authorization", LOGIN))
            .andExpect(jsonPath("$.sheets.length()").value(0));
    }

    @Test
    @DisplayName("MongoDB를 읽거나 쓰지 못하면 503이다")
    void reportsStoreFailure() throws Exception {
        String body = decision(revision());
        scenario.store().unavailable(true);

        for (MockHttpServletRequestBuilder call : List.of(
            get("/api/v1/quality/review/summary"), get("/api/v1/quality/review/sheets"), get(SHEET),
            post(DECISION).contentType(MediaType.APPLICATION_JSON).content(body),
            get("/api/v1/quality/review/policies"), delete(DELETION))) {
            mvc.perform(call.header("Authorization", LOGIN))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("STORE_UNAVAILABLE"));
        }
    }

    @Test
    @DisplayName("삭제가 정책만 보관하고 멈추면 503이고 다시 보내면 204다")
    void deletionFinishesOnRetry() throws Exception {
        mvc.perform(post(DECISION).header("Authorization", LOGIN).contentType(MediaType.APPLICATION_JSON)
            .content(decision(revision()))).andExpect(status().isOk());
        scenario.store().failObservationWrites(true);

        mvc.perform(delete(DELETION).header("Authorization", LOGIN)).andExpect(status().isServiceUnavailable());

        assertThat(scenario.store().activePolicy(SITE)).isEmpty();
        scenario.store().failObservationWrites(false);
        mvc.perform(delete(DELETION).header("Authorization", LOGIN)).andExpect(status().isNoContent());
        assertThat(scenario.store().activeObservation(SITE)).isEmpty();
    }

    @Test
    @DisplayName("정책 사본을 아직 올리지 못했으면 모두 503이다")
    void unavailableUntilCopyIsLoaded() throws Exception {
        scenario.close();
        scenario = ReviewScenario.notLoaded();
        mvc = mvc(scenario);

        for (MockHttpServletRequestBuilder call : List.of(
            get("/api/v1/quality/review/summary"), get("/api/v1/quality/review/sheets"), get(SHEET),
            post(DECISION).contentType(MediaType.APPLICATION_JSON).content(decision("x")),
            get("/api/v1/quality/review/policies"), delete(DELETION))) {
            mvc.perform(call.header("Authorization", LOGIN))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("NOT_LOADED"));
        }
    }

    private String revision() {
        return scenario.sheets().sheet(SITE).revision();
    }

    private static String decision(String revision, String... excluded) {
        String signatures = String.join(",", List.of(excluded).stream().map(value -> "\"" + value + "\"").toList());
        return "{\"revision\":\"" + revision + "\",\"excluded\":[" + signatures + "]}";
    }

    private static MockMvc mvc(ReviewScenario scenario) {
        QualityAccess access = new QualityAccess(Clock.systemUTC(), HASH, "", mock(QualitySessionStore.class));
        QualityReviewController controller = new QualityReviewController(scenario.sheets(), scenario.decisions(),
            scenario.deletion());
        return MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new QualityInputErrors())
            .addFilters(QualityApiFilters.of(access))
            .build();
    }
}
