package com.careerform.ai.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.model.chat.client.autoconfigure.ChatClientAutoConfiguration;
import org.springframework.ai.model.openai.autoconfigure.OpenAiChatAutoConfiguration;
import org.springframework.ai.model.tool.autoconfigure.ToolCallingAutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.json.JsonMapper;

import com.careerform.ai.observation.ModelCallObserver;
import com.careerform.ai.openai.OpenAiCallTracing;
import com.careerform.ai.openai.OpenAiClient;

class OpenAiAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(
            ToolCallingAutoConfiguration.class,
            OpenAiChatAutoConfiguration.class,
            ChatClientAutoConfiguration.class,
            OpenAiAutoConfiguration.class))
        .withBean(JsonMapper.class, () -> JsonMapper.builder().build())
        .withPropertyValues(
            "spring.ai.openai.api-key=synthetic-test-key",
            "spring.ai.openai.chat.model=gpt-4o-mini",
            "spring.ai.openai.timeout=30s");

    @Test
    @DisplayName("스위치를 켠 경우에만 OpenAI 클라이언트와 상호작용용 ChatClient를 만든다")
    void registersOnlyWhenSwitchedOn() {
        runner.run(context -> assertThat(context).doesNotHaveBean(OpenAiClient.class));
        runner.withPropertyValues("career-form.ai.openai.enabled=false")
            .run(context -> assertThat(context).doesNotHaveBean(OpenAiClient.class)
                .doesNotHaveBean(OpenAiAutoConfiguration.INTERACTION_CHAT_CLIENT));
        runner.withPropertyValues("career-form.ai.openai.enabled=true")
            .run(context -> assertThat(context).hasSingleBean(OpenAiClient.class)
                .hasBean(OpenAiAutoConfiguration.INTERACTION_CHAT_CLIENT));
    }

    @Test
    @DisplayName("서비스가 낸 호출 기록·추적 훅을 붙이고, 없으면 기록·추적 없이 만든다")
    void wiresHooks() {
        ModelCallObserver observer = new ModelCallObserver() {
        };
        OpenAiCallTracing tracing = (stage, systemPrompt, input, outputType, json) -> OpenAiCallTracing.Trace.NONE;

        runner.withPropertyValues("career-form.ai.openai.enabled=true")
            .run(context -> {
                OpenAiClient client = context.getBean(OpenAiClient.class);
                assertThat(ReflectionTestUtils.getField(client, "observer")).isSameAs(ModelCallObserver.NONE);
                assertThat(ReflectionTestUtils.getField(client, "tracing")).isSameAs(OpenAiCallTracing.NONE);
            });
        runner.withPropertyValues("career-form.ai.openai.enabled=true")
            .withBean(ModelCallObserver.class, () -> observer)
            .withBean(OpenAiCallTracing.class, () -> tracing)
            .run(context -> {
                OpenAiClient client = context.getBean(OpenAiClient.class);
                assertThat(ReflectionTestUtils.getField(client, "observer")).isSameAs(observer);
                assertThat(ReflectionTestUtils.getField(client, "tracing")).isSameAs(tracing);
            });
    }
}
