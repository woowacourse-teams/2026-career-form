package com.careerform.ai.jev;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import com.careerform.ai.model.ChoiceModel.Question;
import com.careerform.ai.model.AnalysisFailedException;
import com.careerform.ai.policy.RetryPolicy;

/** 공급자가 공식으로 정한 한도만 클라이언트가 강제하고, 나머지는 설정으로 정하는지 본다. */
class JevClientLimitsTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Test
    @DisplayName("질문 수는 제한하지 않는다. 공급자는 토큰으로만 제한한다")
    void sendsAnyNumberOfQuestions() throws Exception {
        Map<String, Question> questions = questions(200);
        HttpClient http = http(reply(200, answers(questions.keySet())));
        JevClient client = client(settings(RetryPolicy.none(), null, null), http, new ArrayList<>());

        assertThat(client.answer(Map.of(), questions)).hasSize(200);
    }

    @Test
    @DisplayName("요청 본문은 공급자 상한 32 MiB까지 보내고, 넘으면 보내지 않는다")
    void requestBodyIsLimitedOnlyByProviderMaximum() throws Exception {
        Map<String, Question> questions = questions(1);
        HttpClient http = http(reply(200, answers(questions.keySet())));
        JevClient client = client(settings(RetryPolicy.none(), null, null), http, new ArrayList<>());

        assertThat(client.answer(Map.of("text", "a".repeat(3_000_000)), questions)).hasSize(1);
        assertThatThrownBy(() -> client.answer(Map.of("text", "a".repeat(32 * 1024 * 1024)), questions))
            .isInstanceOf(AnalysisFailedException.class);
        verify(http, times(1)).sendAsync(any(HttpRequest.class), any());
    }

    @Test
    @DisplayName("응답 크기 상한은 설정했을 때만 적용한다")
    void responseCapIsOptional() throws Exception {
        Map<String, Question> questions = questions(1);
        String body = answers(questions.keySet());

        JevClient uncapped = client(settings(RetryPolicy.none(), null, null), http(reply(200, body)), new ArrayList<>());
        JevClient capped = client(settings(RetryPolicy.none(), null, 10), http(reply(200, body)), new ArrayList<>());

        assertThat(uncapped.answer(Map.of(), questions)).hasSize(1);
        assertThatThrownBy(() -> capped.answer(Map.of(), questions)).isInstanceOf(AnalysisFailedException.class);
    }

    @Test
    @DisplayName("429 재시도 횟수와 대기는 앱이 넘긴 재시도 정책을 따른다")
    void rateLimitRetriesFollowThePolicy() throws Exception {
        Map<String, Question> questions = questions(1);
        List<Duration> sleeps = new ArrayList<>();
        HttpClient http = http(reply(429, "{}"), reply(429, "{}"), reply(200, answers(questions.keySet())));
        JevClient client = client(settings(RetryPolicy.fixed(2, Duration.ofMillis(100)), null, null), http, sleeps);

        assertThat(client.answer(Map.of(), questions)).hasSize(1);
        assertThat(sleeps).containsExactly(Duration.ofMillis(100), Duration.ofMillis(100));

        HttpClient once = http(reply(429, "{}"));
        JevClient noRetry = client(settings(RetryPolicy.none(), null, null), once, new ArrayList<>());
        assertThatThrownBy(() -> noRetry.answer(Map.of(), questions)).isInstanceOf(AnalysisFailedException.class);
        verify(once, times(1)).sendAsync(any(HttpRequest.class), any());
    }

    @Test
    @DisplayName("429 응답의 Retry-After 헤더를 재시도 정책에 넘긴다")
    void passesRetryAfterHeaderToPolicy() throws Exception {
        Map<String, Question> questions = questions(1);
        HttpResponse<String> limited = reply(429, "{}");
        when(limited.headers()).thenReturn(java.net.http.HttpHeaders.of(Map.of("Retry-After", List.of("2")),
            (name, value) -> true));
        HttpClient http = http(limited, reply(200, answers(questions.keySet())));
        List<Duration> sleeps = new ArrayList<>();
        JevClient client = client(settings(RetryPolicy.honorRetryAfter(RetryPolicy.fixed(1, Duration.ofMillis(100))),
            null, null), http, sleeps);

        assertThat(client.answer(Map.of(), questions)).hasSize(1);
        assertThat(sleeps).containsExactly(Duration.ofSeconds(2));
    }

    @Test
    @DisplayName("응답 대기 시간과 재시도에 앱이 정하던 상한을 두지 않고, 연결 대기는 설정했을 때만 쓴다")
    void timeoutsHaveNoLocalUpperBound() {
        assertThatCode(() -> new JevClient(new JevSettings("key", "jev-test", 30_000, 0.8, true,
            RetryPolicy.exponential(10, Duration.ofSeconds(1)), 2_000, null), null, null)).doesNotThrowAnyException();
        assertThatCode(() -> new JevClient(settings(RetryPolicy.none(), null, null), null, null))
            .doesNotThrowAnyException();
        assertThatThrownBy(() -> new JevClient(new JevSettings("key", "jev-test", 0, 0.8, true, RetryPolicy.none(),
            null, null), null, null)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new JevClient(new JevSettings("key", "jev-test", 1000, 0.8, true, null, null, null),
            null, null)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new JevClient(settings(RetryPolicy.none(), 0, null), null, null))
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
        HttpClient http = http(reply(200, "{}"));
        JevClient client = client(settings(RetryPolicy.none(), null, null), http, new ArrayList<>());

        assertThatThrownBy(() -> client.answer(Map.of(), Map.of("q", new Question("pick", criteria))))
            .isInstanceOf(AnalysisFailedException.class);
        verify(http, never()).sendAsync(any(HttpRequest.class), any());
    }

    private static JevSettings settings(RetryPolicy retry, Integer connectTimeoutMs, Integer maxResponseChars) {
        return new JevSettings("key", "jev-test", 1000, 0.8, true, retry, connectTimeoutMs, maxResponseChars);
    }

    private static JevClient client(JevSettings settings, HttpClient http, List<Duration> sleeps) throws Exception {
        JevClient client = new JevClient(settings, null, null);
        set(client, "http", http);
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

    @SuppressWarnings("unchecked")
    private static HttpClient http(HttpResponse<String>... replies) {
        HttpClient http = mock(HttpClient.class);
        CompletableFuture<HttpResponse<String>>[] futures = new CompletableFuture[replies.length];
        for (int index = 0; index < replies.length; index++) {
            futures[index] = CompletableFuture.completedFuture(replies[index]);
        }
        CompletableFuture<HttpResponse<String>>[] rest = java.util.Arrays.copyOfRange(futures, 1, futures.length);
        when(http.sendAsync(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
            .thenReturn(futures[0], rest);
        return http;
    }

    @SuppressWarnings("unchecked")
    private static HttpResponse<String> reply(int status, String body) {
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(status);
        when(response.body()).thenReturn(body);
        return response;
    }

    private static void set(JevClient client, String name, Object value) throws Exception {
        Field field = JevClient.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(client, value);
    }
}
