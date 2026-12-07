package com.careerform.ai.openai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.careerform.ai.model.AnalysisFailedException;
import com.careerform.ai.model.ChoiceModel;
import com.careerform.ai.observation.ModelCallObserver;
import com.careerform.ai.openai.OpenAiChoiceModelTest.FakeTransport;
import com.careerform.ai.openai.OpenAiChoiceSettings.Protocol;
import com.careerform.ai.openai.OpenAiChoiceSettings.ResponseFormat;
import com.careerform.ai.policy.RetryPolicy;

@DisplayName("OpenAI 선택 클라이언트: 공식 한도만 상수로 두고 나머지는 설정으로 받는다")
class OpenAiChoiceClientLimitsTest {

    private static final String SYSTEM_PROMPT = "You answer multiple-choice questions about synthetic test data.";
    private static final String ANSWER = "{\"field_0\":{\"choice\":\"ABSTAIN\",\"confidence\":0.6}}";
    private static final OpenAiTransport.Reply RATE_LIMITED =
        new OpenAiTransport.Reply(429, "{\"error\":{\"code\":\"rate_limit_exceeded\"}}");

    private static Map<String, ChoiceModel.Question> questions() {
        Map<String, String> criteria = new LinkedHashMap<>();
        criteria.put("synthetic.field", "Synthetic field");
        criteria.put(ChoiceModel.ABSTAIN, "No supported field");
        return Map.of("field_0", new ChoiceModel.Question("Pick one.", criteria));
    }

    private static OpenAiTransport.Reply ok(String padding) {
        String content = ANSWER.replace("\"", "\\\"");
        return new OpenAiTransport.Reply(200, "{\"model\":\"gpt-synthetic\",\"choices\":[{\"finish_reason\":\"stop\","
            + "\"message\":{\"role\":\"assistant\",\"content\":\"" + content + "\"}}]" + padding + "}");
    }

    private static OpenAiChoiceSettings settings(RetryPolicy retry, Integer maxResponseChars) {
        return new OpenAiChoiceSettings(SYSTEM_PROMPT, Protocol.of("openai", ResponseFormat.JSON_OBJECT, null),
            "gpt-synthetic", 0.8, retry, maxResponseChars);
    }

    @Test
    @DisplayName("요청 본문 크기는 공식 한도가 없으므로 200만 자를 넘어도 보낸다")
    void sendsLargeRequests() {
        FakeTransport transport = new FakeTransport(ok(""));
        OpenAiChoiceClient client = new OpenAiChoiceClient(transport, settings(RetryPolicy.none(), null), delay -> { });

        client.answer(Map.of("text", "x".repeat(2_000_001)), questions());

        assertThat(transport.bodies).singleElement().satisfies(body -> assertThat(body.length()).isGreaterThan(2_000_001));
    }

    @Test
    @DisplayName("응답 본문 상한은 설정했을 때만 적용한다")
    void responseCapIsOptional() {
        String padding = "," + "\"pad\":\"" + "y".repeat(2_000_001) + "\"";
        OpenAiChoiceClient unlimited =
            new OpenAiChoiceClient(new FakeTransport(ok(padding)), settings(RetryPolicy.none(), null), delay -> { });
        assertThat(unlimited.answer(Map.of(), questions())).containsKey("field_0");

        OpenAiChoiceClient capped =
            new OpenAiChoiceClient(new FakeTransport(ok(padding)), settings(RetryPolicy.none(), 1000), delay -> { });
        assertThatThrownBy(() -> capped.answer(Map.of(), questions())).isInstanceOf(AnalysisFailedException.class);
    }

    @Test
    @DisplayName("429 재시도 횟수와 대기는 넘겨받은 정책을 따르고 횟수 상한을 두지 않는다")
    void followsGivenRetryPolicy() throws Exception {
        List<OpenAiTransport.Reply> replies = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            replies.add(RATE_LIMITED);
        }
        replies.add(ok(""));
        FakeTransport transport = new FakeTransport(replies.toArray(OpenAiTransport.Reply[]::new));
        List<Duration> delays = new ArrayList<>();
        OpenAiChoiceClient client = new OpenAiChoiceClient(transport,
            settings(RetryPolicy.fixed(6, Duration.ofSeconds(1)), null), delays::add);

        client.answer(Map.of(), questions());

        assertThat(transport.bodies).hasSize(7);
        assertThat(delays).hasSize(6).containsOnly(Duration.ofSeconds(1));

        FakeTransport once = new FakeTransport(RATE_LIMITED);
        OpenAiChoiceClient none = new OpenAiChoiceClient(once, settings(RetryPolicy.none(), null), delay -> { });
        assertThatThrownBy(() -> none.answer(Map.of(), questions())).isInstanceOf(AnalysisFailedException.class);
        assertThat(once.bodies).hasSize(1);
    }

    @Test
    @DisplayName("관찰자를 넘기면 호출 시작·끝을 공급자 이름으로 알리고, 실패도 한 번 알린다")
    void reportsCallsToObserver() {
        List<String> started = new ArrayList<>();
        List<ModelCallObserver.Finished> finished = new ArrayList<>();
        ModelCallObserver observer = new ModelCallObserver() {
            @Override
            public void started(String provider, String stage) {
                started.add(provider + ":" + stage);
            }

            @Override
            public void finished(ModelCallObserver.Finished call) {
                finished.add(call);
            }
        };
        OpenAiChoiceClient client = new OpenAiChoiceClient(new FakeTransport(ok(""), RATE_LIMITED),
            settings(RetryPolicy.none(), null), delay -> { }, observer);

        client.answer(Map.of(), questions());
        assertThatThrownBy(() -> client.withModel("gpt-other").choose(Map.of(), questions()))
            .isInstanceOf(AnalysisFailedException.class);

        assertThat(started).containsExactly("openai:answer", "openai:choose");
        assertThat(finished).extracting(ModelCallObserver.Finished::operation).containsOnly("analysis");
        assertThat(finished.get(0).failure()).isNull();
        assertThat(finished.get(0).observedModel()).isEqualTo("gpt-synthetic");
        assertThat(finished.get(1).failure()).isInstanceOf(AnalysisFailedException.class);
    }

    @Test
    @DisplayName("재시도 정책이 없거나 응답 상한이 1 미만이면 만들 때 거부한다")
    void rejectsInvalidSettings() {
        FakeTransport transport = new FakeTransport();
        assertThatThrownBy(() -> new OpenAiChoiceClient(transport, settings(null, null), delay -> { }))
            .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new OpenAiChoiceClient(transport, settings(RetryPolicy.none(), 0), delay -> { }))
            .isInstanceOf(IllegalStateException.class);
    }
}
