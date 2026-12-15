package com.careerform.ai.jev;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.ConnectException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.careerform.ai.jev.JevTransport.Reply;
import com.careerform.ai.model.ChoiceModel.Question;
import com.careerform.ai.model.FailureKind;
import com.careerform.ai.model.ModelCallFailedException;
import com.careerform.ai.model.TokenLimitExceededException;
import com.careerform.ai.policy.RetryPolicy;

@DisplayName("JEV 클라이언트: 실패를 공통 분류로 올린다")
class JevClientFailureKindTest {

    private static final Map<String, Question> QUESTIONS =
        Map.of("q", new Question("pick", Map.of("A", "a", JevClient.ABSTAIN, "none")));

    @ParameterizedTest(name = "{0} 응답은 {1}")
    @CsvSource({
        "529, PROVIDER_REJECTED", "500, PROVIDER_REJECTED", "503, PROVIDER_REJECTED",
        "429, RATE_LIMITED", "401, ACCOUNT",
        "400, BAD_REQUEST", "413, BAD_REQUEST", "415, BAD_REQUEST", "422, BAD_REQUEST"
    })
    void classifiesRejectedStatus(int status, FailureKind kind) {
        assertFailure(() -> client(body -> Reply.of(status, "{}")).answer(Map.of(), QUESTIONS),
            failure -> assertThat(failure.kind()).isEqualTo(kind));
        assertFailure(() -> client(body -> Reply.of(status, "{}")).choose(Map.of(), QUESTIONS),
            failure -> assertThat(failure.kind()).isEqualTo(kind));
    }

    @Test
    @DisplayName("공급자가 알려 준 대기 시간을 실패에 담는다")
    void carriesRetryAfter() {
        Reply limited = new Reply(429, "{}", Optional.of(Duration.ofSeconds(2)));
        Reply overloaded = new Reply(529, "{}", Optional.of(Duration.ofMillis(300)));

        assertFailure(() -> client(body -> limited).answer(Map.of(), QUESTIONS),
            failure -> assertThat(failure.retryAfter()).contains(Duration.ofSeconds(2)));
        assertFailure(() -> client(body -> overloaded).choose(Map.of(), QUESTIONS),
            failure -> assertThat(failure.retryAfter()).contains(Duration.ofMillis(300)));
        assertFailure(() -> client(body -> Reply.of(429, "{}")).answer(Map.of(), QUESTIONS),
            failure -> assertThat(failure.retryAfter()).isEmpty());
    }

    @Test
    @DisplayName("시간 초과와 연결 실패는 무응답 장애이고 원인을 담는다")
    void classifiesTransportFailures() {
        JevTransport timeout = body -> {
            throw new CompletionException(new TimeoutException());
        };
        JevTransport refused = body -> {
            throw new CompletionException(new ConnectException());
        };

        assertFailure(() -> client(timeout).answer(Map.of(), QUESTIONS), failure -> {
            assertThat(failure.kind()).isEqualTo(FailureKind.PROVIDER_UNREACHABLE);
            assertThat(failure).hasRootCauseInstanceOf(TimeoutException.class);
        });
        assertFailure(() -> client(refused).choose(Map.of(), QUESTIONS), failure -> {
            assertThat(failure.kind()).isEqualTo(FailureKind.PROVIDER_UNREACHABLE);
            assertThat(failure).hasRootCauseInstanceOf(ConnectException.class);
        });
    }

    @Test
    @DisplayName("200인데 해석할 수 없는 응답과 보낼 수 없는 질문은 요청 오류다")
    void classifiesUnusableResponseAndQuestion() {
        List<String> sent = new ArrayList<>();
        JevTransport recording = body -> {
            sent.add(body);
            return Reply.of(200, "{}");
        };
        Map<String, Question> withoutAbstain = Map.of("q", new Question("pick", Map.of("A", "a")));

        assertFailure(() -> client(body -> Reply.of(200, "not json")).answer(Map.of(), QUESTIONS),
            failure -> assertThat(failure.kind()).isEqualTo(FailureKind.BAD_REQUEST));
        assertFailure(() -> client(body -> Reply.of(200, "{}")).choose(Map.of(), QUESTIONS),
            failure -> assertThat(failure.kind()).isEqualTo(FailureKind.BAD_REQUEST));
        assertFailure(() -> client(recording).answer(Map.of(), withoutAbstain),
            failure -> assertThat(failure.kind()).isEqualTo(FailureKind.BAD_REQUEST));
        assertThat(sent).isEmpty();
    }

    @Test
    @DisplayName("입력 토큰 초과는 지금처럼 토큰 한도 예외로 알린다")
    void tokenLimitStaysItsOwnException() {
        Reply tokenLimit = Reply.of(400, "{\"error_type\":\"max_tokens_exceeded\"}");

        assertThatThrownBy(() -> client(body -> tokenLimit).answer(Map.of(), QUESTIONS))
            .isInstanceOf(TokenLimitExceededException.class);
    }

    private static void assertFailure(ThrowingCallable call, Consumer<ModelCallFailedException> requirements) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ModelCallFailedException.class, requirements);
    }

    private static JevClient client(JevTransport transport) {
        JevSettings settings = new JevSettings("key", "jev-test", 1000, 0.8, true, RetryPolicy.none(), null, null);
        return new JevClient(transport, settings, null, null);
    }
}
