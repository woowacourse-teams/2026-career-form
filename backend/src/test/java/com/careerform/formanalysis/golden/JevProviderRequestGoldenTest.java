package com.careerform.formanalysis.golden;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.careerform.formanalysis.generic.GenericFieldsJevHttp;

@SpringBootTest(properties = {
    "spring.mongodb.uri=mongodb://localhost/career-form-test",
    "career-form.analysis.enabled=true",
    "career-form.analysis.provider=jev",
    "career-form.analysis.jev.api-key=synthetic-test-key",
    "career-form.analysis.jev.data-policy-reviewed=true",
    "career-form.analysis.jev.section-cache.enabled=false"
})
@AutoConfigureMockMvc
@Import(JevProviderRequestGoldenTest.Doubles.class)
@DisplayName("JEV로 나가는 요청 본문은 패키지 재배치 전과 같다")
class JevProviderRequestGoldenTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ApplicationContext context;

    private GenericFieldsJevHttp http;

    @BeforeEach
    void captureJevHttp() throws Exception {
        http = new GenericFieldsJevHttp();
        // 다시 보내지 않는 실패로 답해 요청 본문이 호출마다 하나씩만 남게 한다.
        http.respond(call -> new GenericFieldsJevHttp.Reply(400, "{}"));
        ProviderRequestGolden.replaceField(ProviderRequestGolden.bean(context, "JevClient"), "transport", http);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({
        "sections, /api/v1/generic/sections/classify",
        "fields, /api/v1/generic/fields/analyze",
        "interaction-search, /api/v1/generic/interaction-decisions",
        "interaction-calendar, /api/v1/generic/interaction-decisions"
    })
    void sendsTheSameRequestBodies(String name, String path) throws Exception {
        mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(ProviderRequestGolden.request(name)));

        ProviderRequestGolden.verify("jev-" + name, http.bodies());
    }

    @TestConfiguration
    static class Doubles {
        @Bean
        static org.springframework.beans.factory.support.BeanDefinitionRegistryPostProcessor goldenDoubles() {
            return ProviderRequestGolden.noPolicyNoDns();
        }
    }
}
