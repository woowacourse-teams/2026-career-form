package com.careerform.ai.perplexity;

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

import com.careerform.ai.policy.RetryPolicy;

/** Perplexity Decisions API로 보내는 HTTP 전송 한 번. 시간 초과와 연결 실패는 예외로 알리고, 해석과 재시도는 하지 않는다. */
@FunctionalInterface
public interface DeciderTransport {

    URI ENDPOINT = URI.create("https://api.perplexity.ai/v1/decisions");

    Reply send(String body);

    /** {@code retryAfter}는 서버가 알려 준 대기 시간이고 없으면 비어 있다. */
    record Reply(int status, String body, Optional<Duration> retryAfter) {

        private static Reply from(HttpResponse<String> response) {
            Optional<Duration> retryAfter = response.headers().firstValue("Retry-After")
                .flatMap(value -> RetryPolicy.retryAfter(value, Clock.systemUTC()));
            return new Reply(response.statusCode(), response.body(), retryAfter);
        }
    }

    /** 실제 Perplexity API로 보내는 전송. 키는 요청 헤더에만 쓴다. */
    static DeciderTransport http(String apiKey, int timeoutMs) {
        return http(ENDPOINT, apiKey, timeoutMs);
    }

    /** 주소를 정한 전송. 리다이렉트는 따르지 않아 키가 다른 호스트로 가지 않는다. */
    static DeciderTransport http(URI endpoint, String apiKey, int timeoutMs) {
        if (apiKey == null || apiKey.isBlank() || timeoutMs < 1) {
            throw new IllegalStateException("Invalid Perplexity configuration");
        }
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofMillis(timeoutMs)).build();
        return body -> {
            HttpRequest request = HttpRequest.newBuilder(endpoint)
                .timeout(Duration.ofMillis(timeoutMs))
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();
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
}
