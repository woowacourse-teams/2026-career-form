package com.careerform.ai.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.test.util.ReflectionTestUtils;

import com.careerform.ai.jev.JevCallTracing;
import com.careerform.ai.jev.JevChoiceModel;
import com.careerform.ai.jev.JevClient;
import com.careerform.ai.model.ChoiceModel.Question;
import com.careerform.ai.jev.JevSettings;
import com.careerform.ai.jev.JevTransport;
import com.careerform.ai.observation.ModelCallObserver;
import com.careerform.ai.policy.RetryPolicy;

class JevAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(JevAutoConfiguration.class))
        .withPropertyValues("career-form.analysis.jev.api-key=synthetic-test-key");

    @Test
    @DisplayName("스위치를 켠 경우에만 JEV 클라이언트와 선택 모델 포트를 만든다")
    void registersOnlyWhenSwitchedOn() {
        runner.run(context -> assertThat(context).doesNotHaveBean(JevClient.class));
        runner.withPropertyValues("career-form.ai.jev.enabled=false")
            .run(context -> assertThat(context).doesNotHaveBean(JevClient.class));
        runner.withPropertyValues("career-form.ai.jev.enabled=true", "career-form.analysis.jev.model=jev-synthetic")
            .run(context -> {
                assertThat(context).hasSingleBean(JevClient.class).hasSingleBean(JevChoiceModel.class);
                assertThat(context.getBean(JevChoiceModel.class).model()).isEqualTo("jev-synthetic");
                assertThat(context.getBean(JevChoiceModel.class).provider()).isEqualTo("jev");
            });
    }

    @Test
    @DisplayName("클라이언트가 쓰는 설정을 빈으로 내서 서비스가 같은 값을 다시 읽지 않게 한다")
    void exposesSettingsUsedByTheClient() {
        runner.withPropertyValues("career-form.ai.jev.enabled=true", "career-form.analysis.jev.model=jev-synthetic",
                "career-form.analysis.jev.min-confidence=0.65")
            .run(context -> {
                JevSettings settings = context.getBean(JevSettings.class);
                assertThat(settings.model()).isEqualTo("jev-synthetic");
                assertThat(settings.minConfidence()).isEqualTo(0.65);
                assertThat(context.getBean(JevChoiceModel.class).model()).isEqualTo(settings.model());
            });
        runner.withPropertyValues("career-form.ai.jev.enabled=true")
            .run(context -> assertThat(context.getBean(JevSettings.class).minConfidence()).isEqualTo(0.8));
    }

    @Test
    @DisplayName("서비스가 훅을 내지 않으면 기록·추적 없이 만든다")
    void usesNoOpHooksByDefault() {
        runner.withPropertyValues("career-form.ai.jev.enabled=true")
            .run(context -> {
                JevClient client = context.getBean(JevClient.class);
                assertThat(ReflectionTestUtils.getField(client, "tracing")).isSameAs(JevCallTracing.NONE);
                assertThat(ReflectionTestUtils.getField(client, "observer")).isSameAs(ModelCallObserver.NONE);
            });
    }

    @Test
    @DisplayName("서비스가 낸 호출 기록·추적 훅을 클라이언트에 붙인다")
    void usesHooksProvidedByTheService() {
        ModelCallObserver observer = new ModelCallObserver() {
        };
        JevCallTracing tracing = new JevCallTracing() {
            @Override
            public Trace beginChoose(Object state, Map<String, Question> questions) {
                return Trace.NONE;
            }

            @Override
            public Trace beginAnswer(Object state, Map<String, Question> questions) {
                return Trace.NONE;
            }
        };

        runner.withPropertyValues("career-form.ai.jev.enabled=true")
            .withBean(ModelCallObserver.class, () -> observer)
            .withBean(JevCallTracing.class, () -> tracing)
            .run(context -> {
                JevClient client = context.getBean(JevClient.class);
                assertThat(ReflectionTestUtils.getField(client, "tracing")).isSameAs(tracing);
                assertThat(ReflectionTestUtils.getField(client, "observer")).isSameAs(observer);
            });
    }

    @Test
    @DisplayName("429 재시도는 설정값의 지수 백오프를 기본으로 쓰고, 서비스가 낸 정책이 있으면 그것을 쓴다")
    void rateLimitRetryDefaultsToExponentialAndCanBeReplaced() {
        runner.withPropertyValues("career-form.ai.jev.enabled=true", "career-form.analysis.jev.rate-limit-retries=2",
                "career-form.analysis.jev.rate-limit-backoff=300ms")
            .run(context -> {
                JevSettings settings = context.getBean(JevSettings.class);
                assertThat(settings.rateLimitRetry().delayBefore(0)).contains(java.time.Duration.ofMillis(300));
                assertThat(settings.rateLimitRetry().delayBefore(1)).contains(java.time.Duration.ofMillis(600));
                assertThat(settings.rateLimitRetry().delayBefore(2)).isEmpty();
                assertThat(settings.connectTimeoutMs()).isNull();
                assertThat(settings.maxResponseChars()).isNull();
            });
        RetryPolicy fixed = RetryPolicy.fixed(1, java.time.Duration.ofSeconds(3));
        runner.withPropertyValues("career-form.ai.jev.enabled=true", "career-form.analysis.jev.connect-timeout-ms=1500")
            .withBean(JevAutoConfiguration.RATE_LIMIT_RETRY, RetryPolicy.class, () -> fixed)
            .run(context -> {
                JevSettings settings = context.getBean(JevSettings.class);
                assertThat(settings.rateLimitRetry()).isSameAs(fixed);
                assertThat(settings.connectTimeoutMs()).isEqualTo(1500);
            });
    }

    @Test
    @DisplayName("429 재시도 방식을 설정으로 고르고, Retry-After를 따를지도 정한다")
    void rateLimitStrategyIsSelectable() {
        runner.withPropertyValues("career-form.ai.jev.enabled=true", "career-form.analysis.jev.rate-limit-strategy=fixed",
                "career-form.analysis.jev.rate-limit-backoff=200ms")
            .run(context -> {
                RetryPolicy retry = context.getBean(JevSettings.class).rateLimitRetry();
                assertThat(retry.delayBefore(1)).contains(java.time.Duration.ofMillis(200));
                assertThat(retry.delayBefore(0, java.util.Optional.of(java.time.Duration.ofSeconds(9))))
                    .contains(java.time.Duration.ofMillis(200));
            });
        runner.withPropertyValues("career-form.ai.jev.enabled=true", "career-form.analysis.jev.rate-limit-strategy=linear",
                "career-form.analysis.jev.rate-limit-backoff=200ms", "career-form.analysis.jev.honor-retry-after=true")
            .run(context -> {
                RetryPolicy retry = context.getBean(JevSettings.class).rateLimitRetry();
                assertThat(retry.delayBefore(1)).contains(java.time.Duration.ofMillis(400));
                assertThat(retry.delayBefore(0, java.util.Optional.of(java.time.Duration.ofSeconds(9))))
                    .contains(java.time.Duration.ofSeconds(9));
            });
        runner.withPropertyValues("career-form.ai.jev.enabled=true",
                "career-form.analysis.jev.rate-limit-strategy=exponential-jitter",
                "career-form.analysis.jev.rate-limit-max-backoff=300ms")
            .run(context -> assertThat(context.getBean(JevSettings.class).rateLimitRetry().delayBefore(1).orElseThrow())
                .isBetween(java.time.Duration.ZERO, java.time.Duration.ofMillis(300)));
        runner.withPropertyValues("career-form.ai.jev.enabled=true", "career-form.analysis.jev.rate-limit-strategy=random")
            .run(context -> assertThat(context).hasFailed());
    }

    @Test
    @DisplayName("서비스가 같은 타입의 빈을 직접 내면 자동 구성은 물러난다")
    void backsOffWhenTheServiceDefinesTheClient() {
        JevSettings settings =
            new JevSettings("k", "jev-custom", 1000, 0.8, true, RetryPolicy.none(), null, null);
        JevClient custom = new JevClient(JevTransport.http(settings), settings, null, null);

        runner.withPropertyValues("career-form.ai.jev.enabled=true")
            .withBean("customJevClient", JevClient.class, () -> custom)
            .run(context -> {
                assertThat(context).hasSingleBean(JevClient.class).hasBean("customJevClient");
                assertThat(context.getBean(JevChoiceModel.class).model()).isEqualTo("jev-custom");
            });
    }
}
