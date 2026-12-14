package com.careerform.ai.perplexity;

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

import com.careerform.ai.observation.Timeouts;
import com.careerform.ai.perplexity.DeciderTransport.Reply;

@DisplayName("Perplexity Decider HTTP 전송")
class DeciderTransportTest {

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
        server.createContext("/v1/decisions", exchange -> {
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            received.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.getResponseHeaders().add("Retry-After", "3");
            byte[] reply = "{\"error\":{}}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(429, reply.length);
            exchange.getResponseBody().write(reply);
            exchange.close();
        });

        Reply reply = DeciderTransport.http(endpoint(), "synthetic-key", 5000).send("{\"이름\":1}");

        assertThat(authorization.get()).isEqualTo("Bearer synthetic-key");
        assertThat(received.get()).isEqualTo("{\"이름\":1}");
        assertThat(reply.status()).isEqualTo(429);
        assertThat(reply.body()).isEqualTo("{\"error\":{}}");
        assertThat(reply.retryAfter()).contains(Duration.ofSeconds(3));
    }

    @Test
    @DisplayName("응답이 시간 안에 오지 않으면 시간 초과로 실패한다")
    void failsOnTimeout() {
        server.createContext("/v1/decisions", exchange -> { });

        assertThatThrownBy(() -> DeciderTransport.http(endpoint(), "synthetic-key", 100).send("{}"))
            .matches(Timeouts::isTimeout);
    }

    @Test
    @DisplayName("키가 없거나 시간 제한이 1ms 미만이면 만들 때 거부한다")
    void rejectsInvalidConfiguration() {
        assertThatThrownBy(() -> DeciderTransport.http(" ", 1000)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> DeciderTransport.http("synthetic-key", 0)).isInstanceOf(IllegalStateException.class);
    }

    private URI endpoint() {
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/v1/decisions");
    }
}
