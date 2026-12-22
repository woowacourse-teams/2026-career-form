package com.careerform.ai.openai;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import com.careerform.ai.policy.RetryAfterHeader;

/**
 * OpenAI Chat Completions(또는 같은 형식의 호환 서버)로 보내는 HTTP 전송 한 번. 시간 초과와 연결 실패는 예외로 알린다.
 * 응답 해석과 재시도는 하지 않는다. 선택 모델과 다른 기능(이력서 추출 등)이 같은 전송을 쓴다.
 */
@FunctionalInterface
public interface OpenAiTransport {

    URI ENDPOINT = URI.create("https://api.openai.com/v1/chat/completions");

    Reply send(String body);

    /** {@code retryAfter}는 공급자가 헤더로 알려 준 대기 시간이다. 없으면 비어 있다. */
    record Reply(int status, String body, Optional<Duration> retryAfter) {

        /** 대기 시간을 알려 주지 않은 응답. */
        public static Reply of(int status, String body) {
            return new Reply(status, body, Optional.empty());
        }

        private static Reply from(HttpResponse<String> response) {
            return new Reply(response.statusCode(), response.body(),
                RetryAfterHeader.read(response.headers(), Clock.systemUTC()));
        }
    }

    /** 실제 OpenAI API로 보내는 전송. 키는 요청 헤더에만 쓴다. */
    static OpenAiTransport http(String apiKey, int timeoutMs) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("Invalid OpenAI choice model configuration");
        }
        return http(ENDPOINT, apiKey, timeoutMs);
    }

    /**
     * 주소를 정한 OpenAI 호환 전송. 주소 검증은 부르는 쪽 책임이다. 키가 없으면(자체 서빙) 인증 헤더를 붙이지 않는다.
     * 리다이렉트는 따르지 않아 키가 다른 호스트로 가지 않는다.
     */
    static OpenAiTransport http(URI endpoint, String apiKey, int timeoutMs) {
        if (endpoint == null || timeoutMs < 1) {
            throw new IllegalStateException("Invalid OpenAI choice model configuration");
        }
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofMillis(timeoutMs)).build();
        return body -> {
            HttpRequest request = request(endpoint, apiKey, timeoutMs, body);
            CompletableFuture<HttpResponse<String>> pending =
                client.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            try {
                return Reply.from(pending.copy().orTimeout(timeoutMs, TimeUnit.MILLISECONDS).join());
            }
            finally {
                if (!pending.isDone()) {
                    pending.cancel(true);
                }
            }
        };
    }

    static HttpRequest request(URI endpoint, String apiKey, int timeoutMs, String body) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(endpoint)
            .timeout(Duration.ofMillis(timeoutMs)).header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
        if (apiKey != null && !apiKey.isBlank()) {
            builder.header("Authorization", "Bearer " + apiKey);
        }
        return builder.build();
    }
}
