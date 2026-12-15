package com.careerform.ai.perplexity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeoutException;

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
import com.careerform.ai.perplexity.DeciderTransport.Reply;
import com.careerform.ai.policy.RetryPolicy;

@DisplayName("Perplexity Decider 선택 모델: 요청 형식, 응답 검증, 재시도")
class DeciderChoiceModelTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String MODEL = "pplx-decider-v1.3";
    private static final String NAME = "personal.name";

    private final List<Duration> delays = new ArrayList<>();

    @Test
    @DisplayName("문서에 있는 필드만 담아 보낸다. 모르는 필드가 있으면 공급자가 400으로 거절한다")
    void sendsOnlyDocumentedFields() {
        FakeTransport transport = new FakeTransport(ok(answer(NAME, 0.9, 0.95, 0.05)));

        model(transport).answer(Map.of("section", Map.of("title", "기본 정보")), questions());

        JsonNode body = JSON.readTree(transport.bodies.getFirst());
        assertThat(body.propertyNames()).containsExactlyInAnyOrder("model", "state", "questions");
        assertThat(body.path("model").asString()).isEqualTo(MODEL);
        assertThat(body.path("state").path("section").path("title").asString()).isEqualTo("기본 정보");
        JsonNode question = body.path("questions").path("field_0");
        assertThat(question.propertyNames()).containsExactlyInAnyOrder("type", "instructions", "criteria");
        assertThat(question.path("type").asString()).isEqualTo("choice");
        assertThat(question.path("instructions").asString()).isEqualTo("Pick one.");
        assertThat(question.path("criteria").path(NAME).asString()).isEqualTo("Full name");
    }

    @Test
    @DisplayName("선택지는 이름순으로 보낸다. Map.copyOf의 순서는 서버를 켤 때마다 달라진다")
    void sendsOptionsInStableOrder() {
        Map<String, String> criteria = new LinkedHashMap<>();
        List.of("d", "b", "e", "a", "c").forEach(key -> criteria.put(key, key));
        criteria.put(ChoiceModel.ABSTAIN, "none");
        FakeTransport transport = new FakeTransport(new Reply(500, "{}", Optional.empty()));

        assertThatThrownBy(() -> model(transport).answer(Map.of(), Map.of("q", Question.of("pick", criteria))))
            .isInstanceOf(AnalysisFailedException.class);

        JsonNode sent = JSON.readTree(transport.bodies.getFirst()).path("questions").path("q").path("criteria");
        assertThat(sent.propertyNames()).containsExactly(ChoiceModel.ABSTAIN, "a", "b", "c", "d", "e");
    }

    @Test
    @DisplayName("공급자가 고른 답, 확신도, 선택지별 확률을 확신도 컷 없이 그대로 돌려준다")
    void returnsJudgementAsIs() {
        FakeTransport transport = new FakeTransport(ok(answer(NAME, 0.2, 0.6, 0.4)));

        Map<String, Judgement> answers = model(transport).answer(Map.of(), questions());

        assertThat(answers).containsExactly(Map.entry("field_0",
            Judgement.of(NAME, 0.2, Map.of(NAME, 0.6, ChoiceModel.ABSTAIN, 0.4))));
    }

    @Test
    @DisplayName("choose는 확신도가 기준 이상인 답만 고르고 나머지는 보류한다")
    void choosesOnlyConfidentAnswers() {
        FakeTransport transport = new FakeTransport(
            ok(answer(NAME, 0.8, 0.9, 0.1)), ok(answer(NAME, 0.79, 0.895, 0.105)));

        assertThat(model(transport).choose(Map.of(), questions())).containsEntry("field_0", NAME);
        assertThat(model(transport).choose(Map.of(), questions())).containsEntry("field_0", ChoiceModel.ABSTAIN);
    }

    @Test
    @DisplayName("질문이 없으면 보내지 않는다")
    void sendsNothingWithoutQuestions() {
        FakeTransport transport = new FakeTransport();

        assertThat(model(transport).answer(Map.of(), Map.of())).isEmpty();
        assertThat(model(transport).choose(Map.of(), Map.of())).isEmpty();
        assertThat(transport.bodies).isEmpty();
    }

    @Test
    @DisplayName("보류 선택지가 없거나 선택지가 공급자 상한 255개를 넘으면 보내지 않는다")
    void refusesUnanswerableQuestions() {
        FakeTransport transport = new FakeTransport();
        Map<String, String> tooMany = new LinkedHashMap<>();
        tooMany.put(ChoiceModel.ABSTAIN, "none");
        for (int index = 0; index < 255; index++) {
            tooMany.put("option_" + index, "option");
        }

        for (Map<String, String> criteria : List.of(Map.of(NAME, "Full name"), tooMany)) {
            assertThatThrownBy(() -> model(transport).answer(Map.of(), Map.of("q", Question.of("pick", criteria))))
                .isInstanceOf(AnalysisFailedException.class);
        }
        assertThat(transport.bodies).isEmpty();
    }

    @ParameterizedTest
    @DisplayName("답 누락, 없는 선택지, 범위 밖 확률, 깨진 본문은 거부한다")
    @ValueSource(strings = {
        "not json",
        "{}",
        "{\"answers\":{}}",
        "{\"answers\":{\"other\":{\"type\":\"choice\",\"choice\":\"ABSTAIN\",\"confidence\":1,"
            + "\"probabilities\":{\"ABSTAIN\":1,\"personal.name\":0}}}}",
        "{\"answers\":{\"field_0\":{\"type\":\"score\",\"choice\":\"ABSTAIN\",\"confidence\":1,"
            + "\"probabilities\":{\"ABSTAIN\":1,\"personal.name\":0}}}}",
        "{\"answers\":{\"field_0\":{\"type\":\"choice\",\"choice\":\"unknown\",\"confidence\":1,"
            + "\"probabilities\":{\"ABSTAIN\":1,\"personal.name\":0}}}}",
        "{\"answers\":{\"field_0\":{\"type\":\"choice\",\"choice\":\"ABSTAIN\",\"confidence\":1.2,"
            + "\"probabilities\":{\"ABSTAIN\":1,\"personal.name\":0}}}}",
        "{\"answers\":{\"field_0\":{\"type\":\"choice\",\"choice\":\"ABSTAIN\",\"confidence\":\"0.9\","
            + "\"probabilities\":{\"ABSTAIN\":1,\"personal.name\":0}}}}",
        "{\"answers\":{\"field_0\":{\"type\":\"choice\",\"choice\":\"ABSTAIN\",\"confidence\":1,"
            + "\"probabilities\":{\"ABSTAIN\":1}}}}",
        "{\"answers\":{\"field_0\":{\"type\":\"choice\",\"choice\":\"ABSTAIN\",\"confidence\":1,"
            + "\"probabilities\":{\"ABSTAIN\":-0.1,\"personal.name\":1.1}}}}",
        "{\"answers\":{\"field_0\":{\"type\":\"choice\",\"choice\":\"ABSTAIN\",\"confidence\":1,"
            + "\"probabilities\":{\"ABSTAIN\":0.5,\"personal.name\":0.3}}}}",
        "{\"answers\":{\"field_0\":{\"type\":\"choice\",\"choice\":\"ABSTAIN\",\"confidence\":0.5,"
            + "\"probabilities\":{\"ABSTAIN\":0.2,\"personal.name\":0.8}}}}",
    })
    void rejectsUnusableResponses(String body) {
        FakeTransport transport = new FakeTransport(new Reply(200, body, Optional.empty()));

        assertThatThrownBy(() -> model(transport).answer(Map.of(), questions()))
            .isInstanceOf(AnalysisFailedException.class);
    }

    @Test
    @DisplayName("429는 정해진 횟수만 다시 보내고, Retry-After가 있으면 그만큼 기다린다")
    void retriesRateLimitWithinPolicy() {
        FakeTransport transport = new FakeTransport(
            new Reply(429, "{}", Optional.of(Duration.ofSeconds(2))),
            new Reply(429, "{}", Optional.empty()),
            ok(answer(NAME, 0.9, 0.95, 0.05)));

        assertThat(model(transport).answer(Map.of(), questions())).containsKey("field_0");
        assertThat(delays).containsExactly(Duration.ofSeconds(2), Duration.ofMillis(100));

        FakeTransport exhausted = new FakeTransport(
            new Reply(429, "{}", Optional.empty()), new Reply(429, "{}", Optional.empty()),
            new Reply(429, "{}", Optional.empty()));
        assertThatThrownBy(() -> model(exhausted).answer(Map.of(), questions()))
            .isInstanceOf(AnalysisFailedException.class);
        assertThat(exhausted.bodies).hasSize(3);
    }

    @ParameterizedTest
    @DisplayName("429가 아닌 실패는 다시 보내지 않는다. 504 본문은 JSON이 아닐 수 있다")
    @ValueSource(ints = {400, 401, 404, 413, 500, 503, 504})
    void doesNotRetryOtherFailures(int status) {
        FakeTransport transport = new FakeTransport(new Reply(status, "<html></html>", Optional.empty()));

        assertThatThrownBy(() -> model(transport).answer(Map.of(), questions()))
            .isInstanceOf(AnalysisFailedException.class);
        assertThat(transport.bodies).hasSize(1);
    }

    @Test
    @DisplayName("시간 초과는 원인을 담은 실패로 알린다")
    void reportsTimeoutAsFailureWithCause() {
        DeciderTransport timeout = body -> {
            throw new CompletionException(new TimeoutException());
        };

        assertThatThrownBy(() -> model(timeout).answer(Map.of(), questions()))
            .isInstanceOf(AnalysisFailedException.class)
            .hasRootCauseInstanceOf(TimeoutException.class);
    }

    @Test
    @DisplayName("호출마다 시작과 끝을 공급자 이름으로 한 번씩 알린다")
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
        FakeTransport transport = new FakeTransport(
            ok(answer(NAME, 0.9, 0.95, 0.05)), new Reply(500, "{}", Optional.empty()));
        DeciderChoiceModel model = new DeciderChoiceModel(
            new DeciderClient(transport, settings(), delays::add, observer));

        model.answer(Map.of(), questions());
        assertThatThrownBy(() -> model.choose(Map.of(), questions())).isInstanceOf(AnalysisFailedException.class);

        assertThat(started).containsExactly("perplexity:answer", "perplexity:choose");
        assertThat(finished.get(0).failure()).isNull();
        assertThat(finished.get(0).observedModel()).isEqualTo(MODEL);
        assertThat(finished.get(1).failure()).isInstanceOf(AnalysisFailedException.class);
    }

    @Test
    @DisplayName("같은 연결로 모델 이름만 바꾼 사본을 만든다")
    void copiesWithAnotherModel() {
        FakeTransport transport = new FakeTransport(ok(answer(NAME, 0.9, 0.95, 0.05)));
        DeciderChoiceModel flash = model(transport).withModel("pplx-decider-flash-v1.3");

        flash.answer(Map.of(), questions());

        assertThat(flash.provider()).isEqualTo("perplexity");
        assertThat(flash.model()).isEqualTo("pplx-decider-flash-v1.3");
        assertThat(JSON.readTree(transport.bodies.getFirst()).path("model").asString())
            .isEqualTo("pplx-decider-flash-v1.3");
    }

    @Test
    @DisplayName("모델 이름이 없거나 확신도 기준이 0~1 밖이거나 재시도 정책이 없으면 만들 때 거부한다")
    void rejectsInvalidSettings() {
        for (DeciderSettings settings : List.of(
            new DeciderSettings(" ", 0.8, RetryPolicy.none()),
            new DeciderSettings(MODEL, 1.1, RetryPolicy.none()),
            new DeciderSettings(MODEL, Double.NaN, RetryPolicy.none()),
            new DeciderSettings(MODEL, 0.8, null))) {
            assertThatThrownBy(() -> new DeciderClient(new FakeTransport(), settings, delays::add,
                ModelCallObserver.NONE)).isInstanceOf(IllegalStateException.class);
        }
    }

    private DeciderChoiceModel model(DeciderTransport transport) {
        return new DeciderChoiceModel(new DeciderClient(transport, settings(), delays::add, ModelCallObserver.NONE));
    }

    private static DeciderSettings settings() {
        return new DeciderSettings(MODEL, 0.8,
            RetryPolicy.honorRetryAfter(RetryPolicy.fixed(2, Duration.ofMillis(100))));
    }

    private static Map<String, Question> questions() {
        return Map.of("field_0",
            Question.of("Pick one.", Map.of(NAME, "Full name", ChoiceModel.ABSTAIN, "No supported field")));
    }

    private static String answer(String choice, double confidence, double name, double abstain) {
        return JSON.writeValueAsString(Map.of("type", "choice", "choice", choice, "confidence", confidence,
            "probabilities", Map.of(NAME, name, ChoiceModel.ABSTAIN, abstain)));
    }

    private static Reply ok(String answer) {
        return new Reply(200, "{\"model\":\"" + MODEL + "\",\"answers\":{\"field_0\":" + answer
            + "},\"usage\":{\"input_tokens\":367,\"output_tokens\":3}}", Optional.empty());
    }

    private static final class FakeTransport implements DeciderTransport {

        private final Deque<Reply> replies;
        private final List<String> bodies = new ArrayList<>();

        private FakeTransport(Reply... replies) {
            this.replies = new ArrayDeque<>(List.of(replies));
        }

        @Override
        public Reply send(String body) {
            bodies.add(body);
            return replies.removeFirst();
        }
    }
}
