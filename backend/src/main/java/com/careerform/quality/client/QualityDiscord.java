package com.careerform.quality.client;

import java.io.InputStream;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import tools.jackson.databind.json.JsonMapper;

public final class QualityDiscord {
    public enum Status { READY, SENDING, SENT, REJECTED, UNKNOWN, NOT_CONFIGURED }

    public record Result(Status status, String messageId) {
        public Result {
            if (status == Status.SENT && (messageId == null || !messageId.matches("[0-9]{1,30}"))) {
                throw new IllegalArgumentException("Missing Discord message identity");
            }
        }

        public static Result of(Status status, String messageId) {
            return new Result(status, messageId);
        }
    }

    @FunctionalInterface public interface Sender { Result send(String message); }

    public record Response(int status, String body) { }

    @FunctionalInterface interface Transport { Response send(String body) throws Exception; }

    @FunctionalInterface interface Pause { void waitFor(long milliseconds) throws InterruptedException; }

    private final Transport transport;
    private final Pause pause;
    private final JsonMapper mapper = JsonMapper.builder().build();

    public QualityDiscord(String webhook) {
        URI uri = configuredUri(webhook);
        if (!"https".equals(uri.getScheme()) || !"discord.com".equals(uri.getHost()) || uri.getPort() != -1
            || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null
            || !uri.getPath().matches("/api/webhooks/[0-9]+/[A-Za-z0-9_-]+")) {
            throw new IllegalArgumentException("Invalid dedicated Discord configuration");
        }
        URI endpoint = URI.create(uri.toASCIIString() + "?wait=true");
        HttpClient client =
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).followRedirects(HttpClient.Redirect.NEVER).build();
        this.transport = body -> {
            HttpRequest request =
                HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(10)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build();
            HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream input = response.body()) {
                byte[] bytes = input.readNBytes(4097);
                return new Response(response.statusCode(), bytes.length > 4096 ? "" : new String(bytes, StandardCharsets.UTF_8));
            }
        };
        this.pause = Thread::sleep;
    }

    public QualityDiscord(Transport transport, Pause pause) {
        this.transport = transport;
        this.pause = pause;
    }

    private static URI configuredUri(String webhook) {
        try {
            return URI.create(webhook);
        } catch (RuntimeException exception) {
            throw new IllegalArgumentException("Invalid dedicated Discord configuration");
        }
    }

    public Result send(String message) {
        if (message.length() > 4096) { return new Result(Status.REJECTED, null); }
        Map<String, List<Object>> mentions = Map.of("parse", List.of());
        String body = mapper.writeValueAsString(message.length() <= 2000
            ? Map.of("content", message, "allowed_mentions", mentions)
            : Map.of("embeds", List.of(Map.of("description", message)), "allowed_mentions", mentions));
        try {
            for (int attempt = 0; attempt <= 3; attempt++) {
                Response response = transport.send(body);
                if (response.status() == 429) {
                    double retry = mapper.readTree(response.body()).path("retry_after").asDouble(-1);
                    if (attempt == 3 || retry < 0 || retry > 10) { return new Result(Status.REJECTED, null); }
                    pause.waitFor((long) Math.ceil(retry * 1000));
                    continue;
                }
                if (response.status() >= 200 && response.status() < 300) {
                    String id = mapper.readTree(response.body()).path("id").asString("");
                    return id.matches("[0-9]{1,30}") ? new Result(Status.SENT, id) : new Result(Status.UNKNOWN, null);
                }
                return new Result(response.status() >= 400 && response.status() < 500 && response.status() != 408
                    ? Status.REJECTED : Status.UNKNOWN, null);
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        } catch (Exception exception) {
            return new Result(Status.UNKNOWN, null);
        }
        return new Result(Status.UNKNOWN, null);
    }
}
