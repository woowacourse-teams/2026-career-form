package com.careerform.formanalysis.api.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.net.ConnectException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.openai.autoconfigure.OpenAiChatProperties;
import org.springframework.ai.model.openai.autoconfigure.OpenAiCommonProperties;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
    "spring.mongodb.uri=mongodb://localhost/career-form-test",
    "career-form.llm.enabled=true",
    "career-form.analysis.provider=openai",
    "career-form.analysis.calendar-provider=openai",
    "CAREER_FORM_LLM_TIMEOUT=41s",
    "spring.ai.openai.timeout=45s",
    "spring.ai.openai.api-key=synthetic-test-key",
    "spring.ai.openai.chat.model=gpt-5.6-luna"
})
@AutoConfigureMockMvc
@Import({
    FormAnalysisEnabledProviderApiTest.FakeProviderConfiguration.class,
    NotRegisteredPolicyConfiguration.class
})
@DisplayName("OpenAI 활성화 API")
class FormAnalysisEnabledProviderApiTest {

    private static final String PRIVATE_MARKER = "private-provider-response-marker";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private FakeChatModel model;

    @Autowired
    private OpenAiCommonProperties openAiCommonProperties;

    @Autowired
    private OpenAiChatProperties openAiChatProperties;

    @BeforeEach
    @DisplayName("가짜 ChatModel 응답을 초기화한다")
    void resetModel() {
        model.respondWith("{}");
    }

    @Test
    @DisplayName("단순한 목록 묶음 응답으로 두 OpenAI 해석기를 연결한다")
    void mapsBothEndpointsThroughTheConfiguredProvider() throws Exception {
        model.respondWith("""
            {"schemaVersion":2,"snapshotId":"snapshot-preparation-1",
             "revealSections":[],
             "addRepeatableGroups":[{"candidateId":"action-direct"}],
             "noActions":[{"candidateId":"action-item"}]}
            """);

        mockMvc.perform(post("/api/v1/preparation/analyze")
                .contentType(MediaType.APPLICATION_JSON)
                .content(fixture("preparation-request-v2.json")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.analysisStatus").value("COMPLETE"))
            .andExpect(jsonPath("$.preparationPlans[0].command")
                .value("ADD_REPEATABLE_GROUP"));

        model.respondWith("""
            {"schemaVersion":2,"snapshotId":"snapshot-fields-1",
             "matches":[{"candidateId":"field-direct",
                         "valueBinding":{"type":"DIRECT","profileFieldKey":"contact.contact.email"}}]}
            """);

        mockMvc.perform(post("/api/v1/fields/analyze")
                .contentType(MediaType.APPLICATION_JSON)
                .content(fixture("fields-request-v2.json")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.analysisStatus").value("COMPLETE"))
            .andExpect(jsonPath("$.fields.length()").value(2))
            .andExpect(jsonPath("$.fields[0].candidateId").value("field-direct"))
            .andExpect(jsonPath("$.fields[0].matchType").value("MATCH"))
            .andExpect(jsonPath("$.fields[1].candidateId").value("field-item"))
            .andExpect(jsonPath("$.fields[1].matchType").value("NO_MATCH"))
            .andExpect(jsonPath("$.fields[1].mappingStatus")
                .value("LLM_SUGGESTED"))
            .andExpect(jsonPath("$.fields[1].interactionStatus").value("BLOCKED"))
            .andExpect(jsonPath("$.fields[1].reasonCodes[0]").value("NO_MATCH"));
    }

    @Test
    @DisplayName("Spring 표준 timeout이 환경변수 timeout보다 우선 적용된다")
    void appliesExplicitTimeoutBeforeEnvironmentTimeoutAndPinsRetries() {
        assertThat(openAiCommonProperties.getTimeout())
            .isEqualTo(Duration.ofSeconds(45));
        assertThat(openAiCommonProperties.getMaxRetries()).isZero();
    }

    @Test
    @DisplayName("OpenAI 출력 한도의 기본 설정을 적용한다")
    void appliesDefaultOpenAiOutputTokenLimit() {
        assertThat(openAiChatProperties.getMaxCompletionTokens()).isEqualTo(8192);
    }

    @Test
    @DisplayName("공통 설정으로 Chat Completion 저장을 활성화한다")
    void enablesChatCompletionStorageFromCommonConfiguration() {
        assertThat(openAiChatProperties.getStore()).isTrue();
    }

    @Test
    @DisplayName("잘못된 action provider 응답을 동일한 PARTIAL 형태로 변환한다")
    void convertsEveryInvalidActionProviderResponseToTheSamePartialShape()
        throws Exception {
        List<String> invalidResponses = List.of(
            "",
            """
                {"schemaVersion":2,"snapshotId":"snapshot-preparation-1",
                 "revealSections":[],"addRepeatableGroups":[],
                 "noActions":[
                   {"candidateId":"action-direct",
                    "executionCount":"private-provider-response-marker"},
                   {"candidateId":"action-item"}]}
                """,
            """
                {"schemaVersion":2,"snapshotId":"snapshot-preparation-1",
                 "revealSections":[],
                 "noActions":[{"candidateId":"action-direct"},
                              {"candidateId":"action-item"}]}
                """,
            """
                {"schemaVersion":2,"snapshotId":"snapshot-preparation-1",
                 "revealSections":[],"addRepeatableGroups":[],
                 "noActions":[{"candidateId":"unknown-action"},
                              {"candidateId":"action-item"}]}
                """,
            """
                {"schemaVersion":2,"snapshotId":"snapshot-preparation-1",
                 "revealSections":[],"addRepeatableGroups":[],
                 "noActions":[null,{"candidateId":"action-item"}]}
                """
        );

        for (String response : invalidResponses) {
            model.respondWith(response);
            assertPreparationPartial();
        }

        model.failWith(new IllegalStateException(PRIVATE_MARKER));
        assertPreparationPartial();
    }

    @Test
    @DisplayName("잘못된 field provider 응답을 동일한 PARTIAL 형태로 변환한다")
    void convertsEveryInvalidFieldProviderResponseToTheSamePartialShape()
        throws Exception {
        List<String> invalidResponses = List.of(
            "",
            """
                {"schemaVersion":2,"snapshotId":"snapshot-fields-1",
                 "matches":[
                   {"candidateId":"field-direct",
                    "profileFieldKey":"contact.contact.email",
                    "private":"private-provider-response-marker"}]}
                """,
            """
                {"schemaVersion":2,"snapshotId":"snapshot-fields-1",
                 "matches":[{"candidateId":"field-direct"}]}
                """,
            """
                {"schemaVersion":2,"snapshotId":"snapshot-fields-1",
                 "matches":[{"candidateId":"unknown-field",
                             "profileFieldKey":"contact.contact.email"}]}
                """,
            """
                {"schemaVersion":2,"snapshotId":"snapshot-fields-1",
                 "matches":[null]}
                """,
            """
                {"schemaVersion":2,"snapshotId":"snapshot-fields-1",
                 "matches":[
                   {"candidateId":"field-direct",
                    "valueBinding":{"type":"DIRECT","profileFieldKey":"contact.contact.email"}},
                   {"candidateId":"field-direct",
                    "valueBinding":{"type":"DIRECT","profileFieldKey":"contact.contact.email"}}]}
                """,
            """
                {"schemaVersion":1,"snapshotId":"snapshot-fields-1",
                 "matches":[]}
                """,
            """
                {"schemaVersion":2,"snapshotId":"another-snapshot",
                 "matches":[]}
                """,
            """
                {"schemaVersion":2,"snapshotId":"snapshot-fields-1",
                 "matches":[{"candidateId":"field-direct",
                             "valueBinding":{"type":"DIRECT","profileFieldKey":"contact.email"}}]}
                """
        );

        for (String response : invalidResponses) {
            model.respondWith(response);
            assertFieldsPartial();
        }

        model.failWith(new IllegalStateException(PRIVATE_MARKER));
        assertFieldsPartial();
    }

    @Test
    @DisplayName("공급자 timeout, 연결 실패와 length 종료를 기존 부분 실패 계약으로 유지한다")
    void preservesPartialContractForProviderRuntimeFailures() throws Exception {
        List<RuntimeException> failures = List.of(
            new RuntimeException(new TimeoutException("private-timeout-marker")),
            new RuntimeException(new ConnectException("private-network-marker"))
        );

        for (RuntimeException failure : failures) {
            model.failWith(failure);
            assertPreparationPartial();
            assertFieldsPartial();
        }

        model.respondWithLength("{\"private\":\"provider-response-marker\"}");
        assertPreparationPartial();
        assertFieldsPartial();
    }

    private void assertPreparationPartial() throws Exception {
        mockMvc.perform(post("/api/v1/preparation/analyze")
                .contentType(MediaType.APPLICATION_JSON)
                .content(fixture("preparation-request-v2.json")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.analysisStatus").value("PARTIAL"))
            .andExpect(jsonPath("$.warningCodes[0]").value("LLM_UNAVAILABLE"))
            .andExpect(jsonPath("$.preparationPlans").isEmpty())
            .andExpect(content().string(not(containsString(PRIVATE_MARKER))));
    }

    private void assertFieldsPartial() throws Exception {
        mockMvc.perform(post("/api/v1/fields/analyze")
                .contentType(MediaType.APPLICATION_JSON)
                .content(fixture("fields-request-v2.json")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.analysisStatus").value("PARTIAL"))
            .andExpect(jsonPath("$.warningCodes[0]").value("LLM_UNAVAILABLE"))
            .andExpect(jsonPath("$.fields").isEmpty())
            .andExpect(content().string(not(containsString(PRIVATE_MARKER))));
    }

    private static String fixture(String name) throws Exception {
        return new ClassPathResource("formanalysis/" + name)
            .getContentAsString(StandardCharsets.UTF_8);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FakeProviderConfiguration {

        @Bean
        FakeChatModel fakeChatModel() {
            return new FakeChatModel();
        }

        @Bean
        @Primary
        ChatClient.Builder testChatClientBuilder(FakeChatModel model) {
            return ChatClient.builder(model);
        }
    }

    static final class FakeChatModel implements ChatModel {

        private Function<Prompt, ChatResponse> behavior;

        void respondWith(String responseJson) {
            behavior = ignored -> new ChatResponse(List.of(
                new Generation(new AssistantMessage(responseJson))
            ));
        }

        void failWith(RuntimeException exception) {
            behavior = ignored -> {
                throw exception;
            };
        }

        void respondWithLength(String responseJson) {
            behavior = ignored -> new ChatResponse(List.of(new Generation(
                new AssistantMessage(responseJson),
                ChatGenerationMetadata.builder().finishReason("length").build()
            )));
        }

        @Override
        public ChatResponse call(Prompt prompt) {
            return behavior.apply(prompt);
        }

        @Override
        public ChatOptions getOptions() {
            return OpenAiChatOptions.builder().build();
        }
    }
}
