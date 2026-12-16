package com.careerform.ai.openai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import com.careerform.ai.openai.OpenAiTransport.Reply;

@DisplayName("OpenAI Decisions 클라이언트: 실패를 공통 분류로 올린다")
class OpenAiDecisionClientFailureKindTest {

    private static final Map<String, Question> QUESTIONS =
        Map.of("q", Question.of("pick", Map.of("A", "a", ChoiceModel.ABSTAIN, "none")));

    @ParameterizedTest(name = "{0} 응답은 {1}")
    @CsvSource({
        "500, PROVIDER_REJECTED", "503, PROVIDER_REJECTED",
        "429, RATE_LIMITED", "401, ACCOUNT", "400, BAD_REQUEST", "404, BAD_REQUEST"
    })
    void classifiesRejectedStatus(int status, FailureKind kind) {
        Reply reply = new Reply(status, "{\"error\":{\"code\":\"other\"}}");

        assertFailure(() -> client(body -> reply).answer(Map.of(), QUESTIONS),
            failure -> assertThat(failure.kind()).isEqualTo(kind));
        assertFailure(() -> client(body -> reply).choose(Map.of(), QUESTIONS),
            failure -> assertThat(failure.kind()).isEqualTo(kind));
    }

    @Test
    @DisplayName("거절 응답이 알려 준 대기 시간을 실패에 함께 담는다")
    void carriesRetryHint() {
        Reply limited = new Reply(429, "{\"error\":{\"code\":\"other\"}}", Optional.of(Duration.ofSeconds(5)));

        assertFailure(() -> client(body -> limited).answer(Map.of(), QUESTIONS),
            failure -> assertThat(failure.retryAfter()).contains(Duration.ofSeconds(5)));
    }

    @Test
    @DisplayName("결제 한도 429는 한도 초과가 아니라 계정 문제다")
    void classifiesQuotaAsAccount() {
        Reply quota = new Reply(429, "{\"error\":{\"type\":\"insufficient_quota\",\"code\":\"insufficient_quota\"}}");

        assertFailure(() -> client(body -> quota).answer(Map.of(), QUESTIONS),
            failure -> assertThat(failure.kind()).isEqualTo(FailureKind.ACCOUNT));
    }

    @Test
    @DisplayName("시간 초과는 무응답 장애, 거절 응답과 깨진 본문은 요청 오류다")
    void classifiesTransportFailureAndUnusableResponse() {
        OpenAiTransport timeout = body -> {
            throw new CompletionException(new TimeoutException());
        };
        Reply refusal = new Reply(200, "{\"model\":\"gpt-6-luna\",\"refusal\":\"no\",\"answers\":[]}");

        assertFailure(() -> client(timeout).answer(Map.of(), QUESTIONS), failure -> {
            assertThat(failure.kind()).isEqualTo(FailureKind.PROVIDER_UNREACHABLE);
            assertThat(failure).hasRootCauseInstanceOf(TimeoutException.class);
        });
        assertFailure(() -> client(body -> refusal).answer(Map.of(), QUESTIONS),
            failure -> assertThat(failure.kind()).isEqualTo(FailureKind.BAD_REQUEST));
        assertFailure(() -> client(body -> new Reply(200, "not json")).answer(Map.of(), QUESTIONS),
            failure -> assertThat(failure.kind()).isEqualTo(FailureKind.BAD_REQUEST));
    }

    private static void assertFailure(ThrowingCallable call, Consumer<ModelCallFailedException> requirements) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ModelCallFailedException.class, requirements);
    }

    private static OpenAiDecisionClient client(OpenAiTransport transport) {
        return new OpenAiDecisionClient(transport, "gpt-6-luna", 0.8,
            ModelCallObserver.NONE);
    }
}
