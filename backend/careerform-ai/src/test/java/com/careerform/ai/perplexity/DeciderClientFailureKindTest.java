package com.careerform.ai.perplexity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.ConnectException;
import java.time.Duration;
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

import com.careerform.ai.model.ChoiceModel;
import com.careerform.ai.model.ChoiceModel.Question;
import com.careerform.ai.model.FailureKind;
import com.careerform.ai.model.ModelCallFailedException;
import com.careerform.ai.observation.ModelCallObserver;
import com.careerform.ai.perplexity.DeciderTransport.Reply;
import com.careerform.ai.policy.RetryPolicy;

@DisplayName("Perplexity Decider 클라이언트: 실패를 공통 분류로 올린다")
class DeciderClientFailureKindTest {

    private static final Map<String, Question> QUESTIONS =
        Map.of("q", Question.of("pick", Map.of("A", "a", ChoiceModel.ABSTAIN, "none")));

    @ParameterizedTest(name = "{0} 응답은 {1}")
    @CsvSource({
        "500, PROVIDER_REJECTED", "502, PROVIDER_REJECTED", "503, PROVIDER_REJECTED", "504, PROVIDER_REJECTED",
        "429, RATE_LIMITED", "401, ACCOUNT",
        "400, BAD_REQUEST", "404, BAD_REQUEST", "405, BAD_REQUEST", "413, BAD_REQUEST"
    })
    void classifiesRejectedStatus(int status, FailureKind kind) {
        Reply reply = new Reply(status, "<html></html>", Optional.empty());

        assertFailure(() -> client(body -> reply).answer(Map.of(), QUESTIONS),
            failure -> assertThat(failure.kind()).isEqualTo(kind));
        assertFailure(() -> client(body -> reply).choose(Map.of(), QUESTIONS),
            failure -> assertThat(failure.kind()).isEqualTo(kind));
    }

    @Test
    @DisplayName("공급자가 알려 준 대기 시간을 실패에 담는다")
    void carriesRetryAfter() {
        Reply limited = new Reply(429, "{}", Optional.of(Duration.ofMillis(700)));

        assertFailure(() -> client(body -> limited).answer(Map.of(), QUESTIONS),
            failure -> assertThat(failure.retryAfter()).contains(Duration.ofMillis(700)));
    }

    @Test
    @DisplayName("시간 초과와 연결 실패는 무응답 장애이고 원인을 담는다")
    void classifiesTransportFailures() {
        DeciderTransport timeout = body -> {
            throw new CompletionException(new TimeoutException());
        };
        DeciderTransport refused = body -> {
            throw new CompletionException(new ConnectException());
        };

        assertFailure(() -> client(timeout).answer(Map.of(), QUESTIONS), failure -> {
            assertThat(failure.kind()).isEqualTo(FailureKind.PROVIDER_UNREACHABLE);
            assertThat(failure).hasRootCauseInstanceOf(TimeoutException.class);
        });
        assertFailure(() -> client(refused).answer(Map.of(), QUESTIONS),
            failure -> assertThat(failure.kind()).isEqualTo(FailureKind.PROVIDER_UNREACHABLE));
    }

    @Test
    @DisplayName("200인데 해석할 수 없는 응답과 보낼 수 없는 질문은 요청 오류다")
    void classifiesUnusableResponseAndQuestion() {
        Reply broken = new Reply(200, "not json", Optional.empty());
        Map<String, Question> withoutAbstain = Map.of("q", Question.of("pick", Map.of("A", "a")));

        assertFailure(() -> client(body -> broken).answer(Map.of(), QUESTIONS),
            failure -> assertThat(failure.kind()).isEqualTo(FailureKind.BAD_REQUEST));
        assertFailure(() -> client(body -> broken).answer(Map.of(), withoutAbstain),
            failure -> assertThat(failure.kind()).isEqualTo(FailureKind.BAD_REQUEST));
    }

    private static void assertFailure(ThrowingCallable call, Consumer<ModelCallFailedException> requirements) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ModelCallFailedException.class, requirements);
    }

    private static DeciderClient client(DeciderTransport transport) {
        DeciderSettings settings = new DeciderSettings("pplx-decider-v1.3", 0.8, RetryPolicy.none());
        return new DeciderClient(transport, settings, delay -> { }, ModelCallObserver.NONE);
    }
}
