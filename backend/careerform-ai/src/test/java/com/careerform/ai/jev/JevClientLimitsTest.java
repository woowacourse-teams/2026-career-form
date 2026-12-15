package com.careerform.ai.jev;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Field;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import com.careerform.ai.model.ChoiceModel.Question;
import com.careerform.ai.jev.JevTransport.Reply;
import com.careerform.ai.model.AnalysisFailedException;
import com.careerform.ai.policy.RetryPolicy;

/** 공급자가 공식으로 정한 한도만 클라이언트가 강제하고, 나머지는 설정으로 정하는지 본다. */
class JevClientLimitsTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final JevTransport UNUSED = body -> {
        throw new AssertionError("전송하면 안 된다");
    };

    @Test
    @DisplayName("질문 수는 제한하지 않는다. 공급자는 토큰으로만 제한한다")
    void sendsAnyNumberOfQuestions() throws Exception {
        Map<String, Question> questions = questions(200);
        FakeTransport http = replies(reply(200, answers(questions.keySet())));
        JevClient client = client(settings(RetryPolicy.none(), null, null), http, new ArrayList<>());

        assertThat(client.answer(Map.of(), questions)).hasSize(200);
    }

    @Test
    @DisplayName("요청 본문은 공급자 상한 32 MiB까지 보내고, 넘으면 보내지 않는다")
    void requestBodyIsLimitedOnlyByProviderMaximum() throws Exception {
        Map<String, Question> questions = questions(1);
        FakeTransport http = replies(reply(200, answers(questions.keySet())));
        JevClient client = client(settings(RetryPolicy.none(), null, null), http, new ArrayList<>());

        assertThat(client.answer(Map.of("text", "a".repeat(3_000_000)), questions)).hasSize(1);
        assertThatThrownBy(() -> client.answer(Map.of("text", "a".repeat(32 * 1024 * 1024)), questions))
            .isInstanceOf(AnalysisFailedException.class);
        assertThat(http.bodies).hasSize(1);
    }

    @Test
    @DisplayName("응답 크기 상한은 설정했을 때만 적용한다")
    void responseCapIsOptional() throws Exception {
        Map<String, Question> questions = questions(1);
        String body = answers(questions.keySet());

        JevClient uncapped = client(settings(RetryPolicy.none(), null, null), replies(reply(200, body)), new ArrayList<>());
        JevClient capped = client(settings(RetryPolicy.none(), null, 10), replies(reply(200, body)), new ArrayList<>());

        assertThat(uncapped.answer(Map.of(), questions)).hasSize(1);
        assertThatThrownBy(() -> capped.answer(Map.of(), questions)).isInstanceOf(AnalysisFailedException.class);
    }

    @Test
    @DisplayName("429 재시도 횟수와 대기는 앱이 넘긴 재시도 정책을 따른다")
    void rateLimitRetriesFollowThePolicy() throws Exception {
        Map<String, Question> questions = questions(1);
        List<Duration> sleeps = new ArrayList<>();
        FakeTransport http = replies(reply(429, "{}"), reply(429, "{}"), reply(200, answers(questions.keySet())));
        JevClient client = client(settings(RetryPolicy.fixed(2, Duration.ofMillis(100)), null, null), http, sleeps);

        assertThat(client.answer(Map.of(), questions)).hasSize(1);
        assertThat(sleeps).containsExactly(Duration.ofMillis(100), Duration.ofMillis(100));

        FakeTransport once = replies(reply(429, "{}"));
        JevClient noRetry = client(settings(RetryPolicy.none(), null, null), once, new ArrayList<>());
        assertThatThrownBy(() -> noRetry.answer(Map.of(), questions)).isInstanceOf(AnalysisFailedException.class);
        assertThat(once.bodies).hasSize(1);
    }

    @Test
    @DisplayName("429 응답의 Retry-After를 재시도 정책에 넘긴다")
    void passesRetryAfterToPolicy() throws Exception {
        Map<String, Question> questions = questions(1);
        Reply limited = new Reply(429, "{}", Optional.of(Duration.ofSeconds(2)));
        FakeTransport http = replies(limited, reply(200, answers(questions.keySet())));
        List<Duration> sleeps = new ArrayList<>();
        JevClient client = client(settings(RetryPolicy.honorRetryAfter(RetryPolicy.fixed(1, Duration.ofMillis(100))),
            null, null), http, sleeps);

        assertThat(client.answer(Map.of(), questions)).hasSize(1);
        assertThat(sleeps).containsExactly(Duration.ofSeconds(2));
    }

    @Test
    @DisplayName("응답 대기 시간과 재시도에 앱이 정하던 상한을 두지 않고, 연결 대기는 설정했을 때만 쓴다")
    void timeoutsHaveNoLocalUpperBound() {
        assertThatCode(() -> new JevClient(UNUSED, new JevSettings("key", "jev-test", 30_000, 0.8, true,
            RetryPolicy.exponential(10, Duration.ofSeconds(1)), 2_000, null), null, null)).doesNotThrowAnyException();
        assertThatCode(() -> new JevClient(UNUSED, settings(RetryPolicy.none(), null, null), null, null))
            .doesNotThrowAnyException();
        assertThatThrownBy(() -> new JevClient(UNUSED, new JevSettings("key", "jev-test", 0, 0.8, true, RetryPolicy.none(),
            null, null), null, null)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new JevClient(UNUSED, new JevSettings("key", "jev-test", 1000, 0.8, true, null, null, null),
            null, null)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new JevClient(UNUSED, settings(RetryPolicy.none(), 0, null), null, null))
            .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("보기 수는 공급자 상한 255개를 넘으면 보내지 않는다")
    void optionsPerQuestionFollowProviderMaximum() throws Exception {
        Map<String, String> criteria = new LinkedHashMap<>();
        criteria.put(JevClient.ABSTAIN, "none");
        for (int index = 0; index < 255; index++) {
            criteria.put("option_" + index, "option");
        }
        FakeTransport http = replies(reply(200, "{}"));
        JevClient client = client(settings(RetryPolicy.none(), null, null), http, new ArrayList<>());

        assertThatThrownBy(() -> client.answer(Map.of(), Map.of("q", new Question("pick", criteria))))
            .isInstanceOf(AnalysisFailedException.class);
        assertThat(http.bodies).isEmpty();
    }

    private static JevSettings settings(RetryPolicy retry, Integer connectTimeoutMs, Integer maxResponseChars) {
        return new JevSettings("key", "jev-test", 1000, 0.8, true, retry, connectTimeoutMs, maxResponseChars);
    }

    private static JevClient client(JevSettings settings, JevTransport transport, List<Duration> sleeps) throws Exception {
        JevClient client = new JevClient(transport, settings, null, null);
        set(client, "sleeper", (JevClient.Sleeper) sleeps::add);
        return client;
    }

    private static Map<String, Question> questions(int count) {
        Map<String, Question> questions = new LinkedHashMap<>();
        for (int index = 0; index < count; index++) {
            questions.put("q" + index, new Question("pick", Map.of("A", "a", JevClient.ABSTAIN, "none")));
        }
        return questions;
    }

    private static String answers(Iterable<String> ids) {
        Map<String, Object> answers = new LinkedHashMap<>();
        for (String id : ids) {
            answers.put(id, Map.of("type", "choice", "choice", "A", "confidence", 0.9,
                "probabilities", Map.of("A", 0.9, JevClient.ABSTAIN, 0.1)));
        }
        return JSON.writeValueAsString(Map.of("model", "jev-test", "answers", answers,
            "usage", Map.of("input_tokens", 1, "output_tokens", 1)));
    }

    private static FakeTransport replies(Reply... replies) {
        return new FakeTransport(replies);
    }

    private static Reply reply(int status, String body) {
        return Reply.of(status, body);
    }

    private static void set(JevClient client, String name, Object value) throws Exception {
        Field field = JevClient.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(client, value);
    }

    /** 정해 둔 응답을 차례로 돌려주고, 다 쓰면 마지막 응답을 되풀이한다. */
    private static final class FakeTransport implements JevTransport {

        private final List<Reply> replies;
        private final List<String> bodies = new ArrayList<>();

        private FakeTransport(Reply... replies) {
            this.replies = List.of(replies);
        }

        @Override
        public Reply send(String body) {
            bodies.add(body);
            return replies.get(Math.min(bodies.size(), replies.size()) - 1);
        }
    }
}
