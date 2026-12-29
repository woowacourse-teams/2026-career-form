package com.careerform.formanalysis.golden;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import com.sun.net.httpserver.HttpServer;

@SpringBootTest(properties = {
    "spring.mongodb.uri=mongodb://localhost/career-form-test",
    "career-form.analysis.enabled=true",
    "career-form.analysis.provider=openai",
    "career-form.analysis.search-provider=openai",
    "career-form.analysis.calendar-provider=openai",
    "spring.ai.openai.api-key=synthetic-test-key",
    "spring.ai.openai.chat.model=gpt-5.6-luna"
})
@AutoConfigureMockMvc
@Import(OpenAiProviderRequestGoldenTest.Doubles.class)
@DisplayName("OpenAI로 나가는 버튼·선택지 결정 요청 본문은 패키지 재배치 전과 같다")
class OpenAiProviderRequestGoldenTest {

    private static final List<String> BODIES = Collections.synchronizedList(new ArrayList<>());
    private static final HttpServer SERVER = start();

    @Autowired
    private MockMvc mockMvc;

    @DynamicPropertySource
    static void openAiEndpoint(DynamicPropertyRegistry registry) {
        registry.add("spring.ai.openai.base-url", () -> "http://localhost:" + SERVER.getAddress().getPort());
    }

    @AfterAll
    static void stop() {
        SERVER.stop(0);
    }

    @BeforeEach
    void clear() {
        BODIES.clear();
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"interaction-search", "interaction-calendar"})
    void sendsTheSameRequestBodies(String name) throws Exception {
        mockMvc.perform(post("/api/v1/generic/interaction-decisions")
            .contentType(MediaType.APPLICATION_JSON).content(ProviderRequestGolden.request(name)));

        ProviderRequestGolden.verify("openai-" + name, List.copyOf(BODIES));
    }

    private static HttpServer start() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/", exchange -> {
                BODIES.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                byte[] reply = "{\"error\":{\"message\":\"golden\"}}".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(500, reply.length);
                exchange.getResponseBody().write(reply);
                exchange.close();
            });
            server.start();
            return server;
        } catch (IOException exception) {
            throw new IllegalStateException(exception);
        }
    }

    @TestConfiguration
    static class Doubles {
        @Bean
        static org.springframework.beans.factory.support.BeanDefinitionRegistryPostProcessor goldenDoubles() {
            return ProviderRequestGolden.noPolicyNoDns();
        }
    }
}
