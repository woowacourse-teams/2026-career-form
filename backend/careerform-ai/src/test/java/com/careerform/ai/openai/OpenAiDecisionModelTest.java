package com.careerform.ai.openai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import com.careerform.ai.model.AnalysisFailedException;
import com.careerform.ai.model.ChoiceModel;
import com.careerform.ai.model.ChoiceModel.Judgement;
import com.careerform.ai.model.ChoiceModel.Question;
import com.careerform.ai.observation.ModelCallObserver;
import com.careerform.ai.openai.OpenAiChoiceModelTest.FakeTransport;
import com.careerform.ai.openai.OpenAiTransport.Reply;
import com.careerform.ai.policy.RetryPolicy;

@DisplayName("OpenAI Decisions 선택 모델: 요청 형식, 응답 검증, 재시도")
class OpenAiDecisionModelTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String NAME = "personal.name";

    private final List<Duration> delays = new ArrayList<>();

    @Test
    @DisplayName("상태는 JSON 문자열 input으로, 질문과 선택지는 배열로 보낸다")
    void sendsDocumentedShape() {
        FakeTransport transport = new FakeTransport(ok(answer(NAME, 0.9, 0.95, 0.05)));

        model(transport).answer(Map.of("title", "기본 정보"), questions());

        JsonNode body = JSON.readTree(transport.bodies.getFirst());
        assertThat(body.propertyNames()).containsExactlyInAnyOrder("model", "input", "questions");
        assertThat(body.path("model").asString()).isEqualTo("gpt-6-luna");
        assertThat(JSON.readTree(body.path("input").asString()).path("title").asString()).isEqualTo("기본 정보");
        JsonNode question = body.path("questions").path(0);
        assertThat(question.propertyNames()).containsExactlyInAnyOrder("type", "name", "instructions", "choices");
        assertThat(question.path("type").asString()).isEqualTo("choice");
        assertThat(question.path("name").asString()).isEqualTo("field_0");
        assertThat(question.path("instructions").asString()).isEqualTo("Pick one.");
        assertThat(question.path("choices").path(0).path("value").asString()).isEqualTo(ChoiceModel.ABSTAIN);
        assertThat(question.path("choices").path(1).path("value").asString()).isEqualTo(NAME);
        assertThat(question.path("choices").path(1).path("description").asString()).isEqualTo("Full name");
    }

    @Test
    @DisplayName("공급자가 고른 답, 확신도, 선택지별 확률을 그대로 돌려준다")
    void returnsJudgementAsIs() {
        FakeTransport transport = new FakeTransport(ok(answer(NAME, 0.2, 0.6, 0.4)));

        assertThat(model(transport).answer(Map.of(), questions())).containsExactly(Map.entry("field_0",
            Judgement.of(NAME, 0.2, Map.of(NAME, 0.6, ChoiceModel.ABSTAIN, 0.4))));
    }

    @Test
    @DisplayName("choose는 확신도가 기준 이상인 답만 고르고 나머지는 보류한다")
    void choosesOnlyConfidentAnswers() {
        FakeTransport transport =
            new FakeTransport(ok(answer(NAME, 0.8, 0.9, 0.1)), ok(answer(NAME, 0.79, 0.89, 0.11)));

        assertThat(model(transport).choose(Map.of(), questions())).containsEntry("field_0", NAME);
        assertThat(model(transport).choose(Map.of(), questions())).containsEntry("field_0", ChoiceModel.ABSTAIN);
    }

    @Test
    @DisplayName("보류 선택지가 없거나 선택지가 하나뿐이면 보내지 않는다")
    void refusesUnanswerableQuestions() {
        FakeTransport transport = new FakeTransport();

        for (Map<String, String> criteria : List.of(Map.of(NAME, "a", "b", "b"), Map.of(ChoiceModel.ABSTAIN, "none"))) {
            assertThatThrownBy(() -> model(transport).answer(Map.of(), Map.of("q", Question.of("pick", criteria))))
                .isInstanceOf(AnalysisFailedException.class);
        }
        assertThat(model(transport).answer(Map.of(), Map.of())).isEmpty();
        assertThat(transport.bodies).isEmpty();
    }

    @ParameterizedTest
    @DisplayName("거절, 답 누락, 없는 선택지, 범위 밖 확률, 깨진 본문은 거부한다")
    @ValueSource(strings = {
        "not json",
        "{\"answers\":[]}",
        "{\"answers\":[{\"type\":\"refusal\",\"name\":\"field_0\"}]}",
        "{\"answers\":[{\"type\":\"choice\",\"name\":\"other\",\"choice\":\"ABSTAIN\",\"confidence\":1,"
            + "\"probabilities\":[{\"value\":\"ABSTAIN\",\"probability\":1},"
            + "{\"value\":\"personal.name\",\"probability\":0}]}]}",
        "{\"answers\":[{\"type\":\"choice\",\"name\":\"field_0\",\"choice\":\"unknown\",\"confidence\":1,"
            + "\"probabilities\":[{\"value\":\"ABSTAIN\",\"probability\":1},"
            + "{\"value\":\"personal.name\",\"probability\":0}]}]}",
        "{\"answers\":[{\"type\":\"choice\",\"name\":\"field_0\",\"choice\":\"ABSTAIN\",\"confidence\":1.5,"
            + "\"probabilities\":[{\"value\":\"ABSTAIN\",\"probability\":1},"
            + "{\"value\":\"personal.name\",\"probability\":0}]}]}",
        "{\"answers\":[{\"type\":\"choice\",\"name\":\"field_0\",\"choice\":\"ABSTAIN\",\"confidence\":1,"
            + "\"probabilities\":[{\"value\":\"ABSTAIN\",\"probability\":1}]}]}",
        "{\"answers\":[{\"type\":\"choice\",\"name\":\"field_0\",\"choice\":\"ABSTAIN\",\"confidence\":1,"
            + "\"probabilities\":[{\"value\":\"ABSTAIN\",\"probability\":0.5},"
            + "{\"value\":\"personal.name\",\"probability\":0.2}]}]}",
    })
    void rejectsUnusableResponses(String body) {
        assertThatThrownBy(() -> model(new FakeTransport(new Reply(200, body))).answer(Map.of(), questions()))
            .isInstanceOf(AnalysisFailedException.class);
    }

    @Test
    @DisplayName("429만 정해진 횟수까지 다시 보내고 다른 실패는 다시 보내지 않는다")
    void retriesOnlyRateLimit() {
        FakeTransport limited = new FakeTransport(new Reply(429, "{}"), ok(answer(NAME, 0.9, 0.95, 0.05)));
        assertThat(model(limited).answer(Map.of(), questions())).containsKey("field_0");
        assertThat(delays).containsExactly(Duration.ofMillis(100));

        FakeTransport failed = new FakeTransport(new Reply(503, "<html>"));
        assertThatThrownBy(() -> model(failed).answer(Map.of(), questions()))
            .isInstanceOf(AnalysisFailedException.class);
        assertThat(failed.bodies).hasSize(1);
    }

    @Test
    @DisplayName("공급자 이름은 기존 OpenAI 방식과 구분된다")
    void hasItsOwnProviderName() {
        assertThat(model(new FakeTransport()).provider()).isEqualTo("openai-decisions");
        assertThat(model(new FakeTransport()).model()).isEqualTo("gpt-6-luna");
    }

    private OpenAiDecisionModel model(OpenAiTransport transport) {
        return new OpenAiDecisionModel(new OpenAiDecisionClient(transport, "gpt-6-luna", 0.8,
            RetryPolicy.fixed(1, Duration.ofMillis(100)), delays::add, ModelCallObserver.NONE));
    }

    private static Map<String, Question> questions() {
        return Map.of("field_0",
            Question.of("Pick one.", Map.of(NAME, "Full name", ChoiceModel.ABSTAIN, "No supported field")));
    }

    private static String answer(String choice, double confidence, double name, double abstain) {
        return JSON.writeValueAsString(Map.of("type", "choice", "name", "field_0", "choice", choice,
            "confidence", confidence, "probabilities", List.of(
                Map.of("value", ChoiceModel.ABSTAIN, "probability", abstain),
                Map.of("value", NAME, "probability", name))));
    }

    private static Reply ok(String answer) {
        return new Reply(200, "{\"model\":\"gpt-6-luna\",\"answers\":[" + answer
            + "],\"usage\":{\"input_tokens\":10,\"output_tokens\":1}}");
    }
}
