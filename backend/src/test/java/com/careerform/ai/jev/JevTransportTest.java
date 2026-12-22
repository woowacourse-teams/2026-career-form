package com.careerform.ai.jev;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.careerform.ai.jev.JevTransport.Reply;
import com.careerform.ai.observation.Timeouts;

@DisplayName("JEV HTTP 전송")
class JevTransportTest {

    private final AtomicReference<String> authorization = new AtomicReference<>();
    private final AtomicReference<String> received = new AtomicReference<>();
    private HttpServer server;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    @DisplayName("Bearer 키와 본문을 보내고 상태, 본문, Retry-After를 돌려준다")
    void sendsBearerKeyAndReadsReply() {
        server.createContext("/v1/systemone", exchange -> {
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            received.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.getResponseHeaders().add("Retry-After", "3");
            byte[] reply = "{\"error\":{}}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(429, reply.length);
            exchange.getResponseBody().write(reply);
            exchange.close();
        });

        Reply reply = JevTransport.http(endpoint(), settings(5000, null)).send("{\"이름\":1}");

        assertThat(authorization.get()).isEqualTo("Bearer synthetic-key");
        assertThat(received.get()).isEqualTo("{\"이름\":1}");
        assertThat(reply.status()).isEqualTo(429);
        assertThat(reply.body()).isEqualTo("{\"error\":{}}");
        assertThat(reply.retryAfter()).contains(Duration.ofSeconds(3));
    }

    @Test
    @DisplayName("retry-after-ms가 있으면 Retry-After보다 먼저 읽는다")
    void prefersRetryAfterMillis() {
        server.createContext("/v1/systemone", exchange -> {
            exchange.getResponseHeaders().add("Retry-After", "3");
            exchange.getResponseHeaders().add("retry-after-ms", "250");
            exchange.sendResponseHeaders(429, -1);
            exchange.close();
        });

        Reply reply = JevTransport.http(endpoint(), settings(5000, null)).send("{}");

        assertThat(reply.retryAfter()).contains(Duration.ofMillis(250));
    }

    @Test
    @DisplayName("응답이 시간 안에 오지 않으면 시간 초과로 실패한다")
    void failsOnTimeout() {
        server.createContext("/v1/systemone", exchange -> { });

        assertThatThrownBy(() -> JevTransport.http(endpoint(), settings(100, 100)).send("{}"))
            .matches(Timeouts::isTimeout);
    }

    @Test
    @DisplayName("연결 대기 시간을 1ms 미만으로 설정하면 만들 때 거부한다")
    void rejectsInvalidConnectTimeout() {
        assertThatThrownBy(() -> JevTransport.http(settings(1000, 0))).isInstanceOf(IllegalStateException.class);
    }

    private static JevSettings settings(int timeoutMs, Integer connectTimeoutMs) {
        return new JevSettings("synthetic-key", "jev-test", timeoutMs, 0.8, true,
            connectTimeoutMs, null);
    }

    private URI endpoint() {
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/v1/systemone");
    }
}
