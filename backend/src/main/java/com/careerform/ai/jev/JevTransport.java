package com.careerform.ai.jev;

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

/** JEV API로 보내는 HTTP 전송 한 번. 시간 초과와 연결 실패는 예외로 알리고, 해석과 재시도는 하지 않는다. */
@FunctionalInterface
public interface JevTransport {

    URI ENDPOINT = URI.create("https://api.typesafe.ai/v1/systemone");

    Reply send(String body);

    /** {@code retryAfter}는 서버가 알려 준 대기 시간이고 없으면 비어 있다. */
    record Reply(int status, String body, Optional<Duration> retryAfter) {

        public static Reply of(int status, String body) {
            return new Reply(status, body, Optional.empty());
        }

        private static Reply from(HttpResponse<String> response) {
            Optional<Duration> retryAfter = response.headers().firstValue("Retry-After")
                .flatMap(value -> RetryPolicy.retryAfter(value, Clock.systemUTC()));
            return new Reply(response.statusCode(), response.body(), retryAfter);
        }
    }

    /** 실제 JEV API로 보내는 전송. 키는 요청 헤더에만 쓴다. */
    static JevTransport http(JevSettings settings) {
        return http(ENDPOINT, settings);
    }

    /** 주소를 정한 전송. 리다이렉트는 따르지 않아 키가 다른 호스트로 가지 않는다. */
    static JevTransport http(URI endpoint, JevSettings settings) {
        HttpClient client = client(settings.connectTimeoutMs());
        return body -> {
            HttpRequest request = HttpRequest.newBuilder(endpoint)
                .timeout(Duration.ofMillis(settings.timeoutMs()))
                .header("Authorization", "Bearer " + settings.apiKey())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();
            CompletableFuture<HttpResponse<String>> pending =
                client.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            try {
                return Reply.from(pending.copy().orTimeout(settings.timeoutMs(), TimeUnit.MILLISECONDS).join());
            }
            finally {
                if (!pending.isDone()) {
                    pending.cancel(true);
                }
            }
        };
    }

    private static HttpClient client(Integer connectTimeoutMs) {
        if (connectTimeoutMs == null) {
            return HttpClient.newHttpClient();
        }
        if (connectTimeoutMs < 1) {
            throw new IllegalStateException("Invalid Jev configuration");
        }
        return HttpClient.newBuilder().connectTimeout(Duration.ofMillis(connectTimeoutMs)).build();
    }
}
