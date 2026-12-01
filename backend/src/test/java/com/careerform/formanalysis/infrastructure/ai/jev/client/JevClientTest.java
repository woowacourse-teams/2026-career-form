package com.careerform.formanalysis.infrastructure.ai.jev.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.net.Authenticator;
import java.net.CookieHandler;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;
import com.careerform.formanalysis.infrastructure.ai.jev.resolver.JevFieldMappingResolver;
import com.careerform.monitoring.tracing.LangSmithTraceRecorder;
import com.careerform.formanalysis.domain.SupportedProfileFields;
import com.careerform.formanalysis.application.port.FieldMappingResolver;
import com.careerform.formanalysis.api.dto.request.FieldsAnalysisRequest;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import com.careerform.formanalysis.exception.ResolverException;
import com.careerform.formanalysis.exception.TokenLimitExceeded;

@ExtendWith(OutputCaptureExtension.class)
class JevClientTest {
    private static final String SECRET = "SYNTHETIC_PRIVATE_8421";
    private static final String FIELD = "contact.contact.addressLine1";

    @Test
    void answerTracesBothGenericStagesWithoutApplyingTheChooseThreshold() throws Exception {
        for (boolean classification : List.of(true, false)) {
            String choice = classification ? "PERSONAL" : FIELD;
            var recorder = recorder();
            var client = tracedClient(response(SECRET, 0.6, Map.of(choice, 0.6, "ABSTAIN", 0.4), choice),
                recorder, true);
            var fields = new SupportedProfileFields();
            var categories = new com.careerform.formanalysis.domain.SectionCategories(fields);
            var model = new JevChoiceModel(client);
            var parts = classification
                ? new com.careerform.formanalysis.infrastructure.ai.ChoiceSectionClassifier(model, categories).promptParts()
                : new com.careerform.formanalysis.infrastructure.ai.ChoiceFieldResolver(model, fields, categories,
                    1, 5, 10, 8000).promptParts();
            var questions = Map.of(SECRET, new JevClient.Choice(
                parts.get("instructions").replace("{questionId}", SECRET),
                Map.of(choice, parts.get("criterion." + choice), "ABSTAIN", parts.get("criterion.ABSTAIN"))));
            Map<String, Object> state = classification
                ? Map.of("sections", Map.of(SECRET, Map.of("title", "email", "labels", List.of("email", SECRET),
                    "controlKinds", List.of("text"), "repeated", false)))
                : Map.of("section", Map.of("label", "email", "category", "PERSONAL"),
                    "fields", Map.of(SECRET, Map.of("label", "email", "placeholder", SECRET, "control", "text")));

            assertThat(client.answer(state, questions)).containsEntry(SECRET,
                new JevClient.Judgement(choice, 0.6, Map.of(choice, 0.6, "ABSTAIN", 0.4)));

            ArgumentCaptor<Map<String, Object>> inputs = ArgumentCaptor.captor();
            verify(recorder).begin(eq("jev"), eq(classification ? "section-classification" : "generic-fields"),
                eq("jev-test"), inputs.capture());
            ArgumentCaptor<Map<String, Object>> outputs = ArgumentCaptor.captor();
            verify(recorder).complete(any(), outputs.capture(),
                eq(Map.of("input_tokens", 7L, "output_tokens", 3L)), isNull(), eq(200));
            assertThat(firstAnswer(outputs.getValue())).containsEntry("providerChoice", choice)
                .containsEntry("confidence", 0.6).containsEntry("probabilities", Map.of(choice, 0.6, "ABSTAIN", 0.4))
                .doesNotContainKeys("clientSelection", "minConfidence", "resolverOutcome");
            assertThat(inputs.getValue().toString() + outputs.getValue()).doesNotContain(SECRET)
                .doesNotContain("UNRECOGNIZED_INSTRUCTION", "UNRECOGNIZED_CRITERION")
                .contains("email");
        }
    }

    @Test
    void answerTracesProviderFailuresWithoutExportingBodies() throws Exception {
        for (int status : List.of(200, 400, 503)) {
            var recorder = recorder();
            var client = tracedClient("", recorder, true);
            String body = status == 400
                ? "{\"error_type\":\"max_tokens_exceeded\",\"detail\":\"" + SECRET + "\"}" : SECRET;
            setHttp(client, new FixedResponseHttpClient(body, status));

            assertThatThrownBy(() -> client.answer(Map.of("sections", Map.of()), questions()))
                .isInstanceOf(status == 400 ? TokenLimitExceeded.class : ResolverException.class);

            verify(recorder).complete(any(), eq(Map.of("outcome", "UNAVAILABLE")), eq(Map.of()),
                eq(status == 400 ? "TOKEN_LIMIT" : status == 200 ? "INVALID_RESPONSE_DATA" : "HTTP_ERROR"),
                eq(status));
        }
    }

    @Test
    void answerTracingFaultsCannotChangeProviderResults() throws Exception {
        for (boolean failBegin : List.of(true, false)) {
            var recorder = recorder();
            if (failBegin) {
                when(recorder.begin(any(), any(), any(), any())).thenThrow(new IllegalStateException(SECRET));
            } else {
                org.mockito.Mockito.doThrow(new IllegalStateException(SECRET)).when(recorder)
                    .complete(any(), any(), any(), any(), any());
            }
            var client = tracedClient(choiceBody(0.6, 0.6, 0.4), recorder, true);
            assertThat(client.answer(Map.of("fields", Map.of(), "section", Map.of()), questions()))
                .containsEntry("decision", new JevClient.Judgement("candidate", 0.6,
                    Map.of("candidate", 0.6, "ABSTAIN", 0.4)));
        }
    }

    @Test
    void answerTracingDisabledDoesNotBuildProjection() throws Exception {
        var recorder = recorder();
        var client = tracedClient(choiceBody(0.6, 0.6, 0.4), recorder, false);
        var reads = new AtomicInteger();

        assertThat(client.answer(new CountedState(reads), questions()).get("decision").confidence()).isEqualTo(0.6);

        assertThat(reads.get()).isEqualTo(1);
        verifyNoInteractions(recorder);
    }

    @Test
    void answerTracesTimeoutWithoutTransportMessage() throws Exception {
        var recorder = recorder();
        var client = tracedClient("", recorder, true);
        var http = mock(HttpClient.class);
        when(http.sendAsync(any(HttpRequest.class),
            org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any()))
            .thenReturn(CompletableFuture.failedFuture(new java.net.http.HttpTimeoutException(SECRET)));
        setHttp(client, http);

        assertThatThrownBy(() -> client.answer(Map.of("sections", Map.of()), questions()))
            .isInstanceOf(ResolverException.class);

        verify(recorder).complete(any(), eq(Map.of("outcome", "UNAVAILABLE")), eq(Map.of()),
            eq("TIMEOUT"), isNull());
    }

    @Test
    void answerTracesNetworkFailureWithoutTransportMessage() throws Exception {
        var recorder = recorder();
        var client = tracedClient("", recorder, true);
        var http = mock(HttpClient.class);
        when(http.sendAsync(any(HttpRequest.class),
            org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any()))
            .thenReturn(CompletableFuture.failedFuture(new java.net.ConnectException(SECRET)));
        setHttp(client, http);

        assertThatThrownBy(() -> client.answer(Map.of("sections", Map.of()), questions()))
            .isInstanceOf(ResolverException.class);

        verify(recorder).complete(any(), eq(Map.of("outcome", "UNAVAILABLE")), eq(Map.of()),
            eq("CONNECTION_NETWORK"), isNull());
    }

    @Test
    void answerCompletesOneTraceAfterRateLimitRetryWithTheFinalStatus() throws Exception {
        for (int status : List.of(200, 503)) {
            var recorder = recorder();
            var client = tracedClient("", recorder, true);
            var http = new FixedResponseHttpClient(List.of(Map.entry(429, "{}"),
                Map.entry(status, status == 200 ? choiceBody(0.6, 0.6, 0.4) : SECRET)));
            var backoffs = new ArrayList<Duration>();
            setHttp(client, http);
            setField(client, "sleeper", (JevClient.Sleeper) backoffs::add);

            if (status == 200) {
                assertThat(client.answer(Map.of("sections", Map.of()), questions()).get("decision").confidence())
                    .isEqualTo(0.6);
            } else {
                assertThatThrownBy(() -> client.answer(Map.of("sections", Map.of()), questions()))
                    .isInstanceOf(ResolverException.class);
            }

            assertThat(http.calls()).isEqualTo(2);
            assertThat(backoffs).containsExactly(Duration.ofMillis(500));
            verify(recorder).begin(eq("jev"), eq("section-classification"), eq("jev-test"), any());
            verify(recorder).complete(any(), any(), any(), eq(status == 200 ? null : "HTTP_ERROR"), eq(status));
        }
    }

    @Test
    void answerReachesTheRealLangSmithTransportWithCorrelatedSafeData() throws Exception {
        var received = new CompletableFuture<tools.jackson.databind.JsonNode>();
        var server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/v1/runs", exchange -> {
            try {
                received.complete(JsonMapper.builder().build().readTree(exchange.getRequestBody().readAllBytes()));
                byte[] body = "{}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            }
            finally {
                exchange.close();
            }
        });
        server.start();
        try (var recorder = new LangSmithTraceRecorder(true, "synthetic-trace-key",
                 "http://127.0.0.1:" + server.getAddress().getPort(), "cf498-test", 1000, 4);
             var context = org.slf4j.MDC.putCloseable("requestId", "6afac74c-268d-4d78-b52b-bfdd034bd2eb")) {
            var client = tracedClient(response(SECRET, 0.6, Map.of(FIELD, 0.6, "ABSTAIN", 0.4)), recorder, true);
            var prompts = com.careerform.formanalysis.infrastructure.ai.ChoiceFieldResolver.promptParts(new SupportedProfileFields());
            var questions = Map.of(SECRET, new JevClient.Choice(
                prompts.get("instructions").replace("{questionId}", SECRET),
                Map.of(FIELD, prompts.get("criterion." + FIELD), "ABSTAIN", prompts.get("criterion.ABSTAIN"))));

            client.answer(Map.of("section", Map.of("label", "email"),
                "fields", Map.of(SECRET, Map.of("label", "email"))), questions);

            var run = received.get(5, java.util.concurrent.TimeUnit.SECONDS);
            assertThat(run.path("name").asString()).isEqualTo("jev.generic-fields");
            assertThat(run.path("extra").path("metadata").path("request_id").asString())
                .isEqualTo("6afac74c-268d-4d78-b52b-bfdd034bd2eb");
            assertThat(run.path("outputs").path("answers").get(0).path("confidence").asDouble()).isEqualTo(0.6);
            assertThat(run.path("outputs").path("usage_metadata").path("input_tokens").asLong()).isEqualTo(7L);
            assertThat(run.toString()).doesNotContain(SECRET, "synthetic-trace-key", "clientSelection", "minConfidence");
        }
        finally {
            server.stop(0);
        }
    }

    @Test
    void recordsRawProviderAnswerAndThresholdedClientSelection() throws Exception {
        for (double confidence : List.of(0.79, 0.9)) {
            var recorder = recorder();
            var client = tracedClient(response(SECRET, confidence, Map.of(FIELD, 0.9, "ABSTAIN", 0.1)), recorder, true);
            var state = Map.of("fields", Map.of(SECRET, Map.of("label", "address line 1", "sectionId", SECRET)),
                "sections", Map.of(SECRET, Map.of("label", "email")));
            var questions = Map.of(SECRET, new JevClient.Choice(JevFieldMappingResolver.instructions(SECRET),
                Map.of(FIELD, "Direct canonical field: " + FIELD, "ABSTAIN", JevFieldMappingResolver.ABSTAIN_CRITERION)));
            String selection = confidence < 0.8 ? "ABSTAIN" : FIELD;
            assertThat(client.choose(state, questions)).containsEntry(SECRET, selection);
            ArgumentCaptor<Map<String, Object>> inputs = ArgumentCaptor.captor();
            verify(recorder).begin(eq("jev"), eq("fields"), eq("jev-test"), inputs.capture());
            ArgumentCaptor<Map<String, Object>> outputs = ArgumentCaptor.captor();
            ArgumentCaptor<Map<String, Number>> usage = ArgumentCaptor.captor();
            verify(recorder).complete(any(), outputs.capture(), usage.capture(), isNull(), eq(200));
            var answer = firstAnswer(outputs.getValue());
            assertThat(answer).containsEntry("providerChoice", FIELD).containsEntry("confidence", confidence)
                .containsEntry("probabilities", Map.of(FIELD, 0.9, "ABSTAIN", 0.1))
                .containsEntry("clientSelection", selection).containsEntry("minConfidence", 0.8)
                .containsEntry("resolverOutcome", confidence < 0.8 ? "NO_MATCH_ABSTAIN" : "MATCH");
            assertThat(usage.getValue()).containsExactlyInAnyOrderEntriesOf(Map.of("input_tokens", 7L, "output_tokens", 3L));
            assertThat(JsonMapper.builder().build().writeValueAsString(Map.of("inputs", inputs.getValue(), "outputs", outputs.getValue())))
                .doesNotContain(SECRET).doesNotContain("DOM_SUCCESS");
        }
    }

    @Test
    void recordsConflictThatTheRealResolverTurnsIntoNoMatch() throws Exception {
        var fields = new SupportedProfileFields();
        Map<String, Double> probabilities = new LinkedHashMap<>();
        fields.keys().forEach(key -> probabilities.put(key, 0.0));
        for (String recipe : List.of("KOREAN_FULL_NAME", "ENGLISH_FULL_NAME_GIVEN_FIRST", "ENGLISH_FULL_NAME_FAMILY_FIRST"))
            probabilities.put(recipe, 0.0);
        probabilities.put(FIELD, 0.9);
        probabilities.put("ABSTAIN", 0.1);
        var recorder = recorder();
        var client = tracedClient(response("field_0", 0.9, probabilities), recorder, true);
        var candidate = new FieldsAnalysisRequest.FieldCandidate(SECRET, FieldsAnalysisRequest.FormElement.INPUT,
            FieldsAnalysisRequest.FormControl.TEXT, FieldsAnalysisRequest.Visibility.VISIBLE, "address line 2",
            SECRET, SECRET, null, false, false, false, null);
        var request = new FieldsAnalysisRequest(2, SECRET, new FieldsAnalysisRequest.Site("example.test", "/"),
            List.of(new FieldsAnalysisRequest.Section(SECRET, null, "address", List.of(candidate), null)));
        var resolution = new JevFieldMappingResolver(client, fields).resolve(request);
        assertThat(resolution.results()).containsExactly(new FieldMappingResolver.NoMatch(SECRET));
        ArgumentCaptor<Map<String, Object>> outputs = ArgumentCaptor.captor();
        verify(recorder).complete(any(), outputs.capture(), any(), isNull(), eq(200));
        assertThat(firstAnswer(outputs.getValue())).containsEntry("providerChoice", FIELD)
            .containsEntry("clientSelection", FIELD).containsEntry("resolverOutcome", "NO_MATCH_CONFLICT");
        assertThat(outputs.getValue().toString()).doesNotContain(SECRET);
    }

    @Test
    void tiesAbstainAndProviderFailuresHaveOnlyFiniteDiagnostics() throws Exception {
        var recorder = recorder();
        var client = tracedClient(response(SECRET, 0.95, Map.of(FIELD, 0.5, "ABSTAIN", 0.5)), recorder, true);
        var state = Map.of("fields", Map.of(SECRET, Map.of("label", "email")));
        var questions = Map.of(SECRET, new JevClient.Choice(JevFieldMappingResolver.instructions(SECRET),
            Map.of(FIELD, "Direct canonical field: " + FIELD, "ABSTAIN", JevFieldMappingResolver.ABSTAIN_CRITERION)));
        assertThat(client.choose(state, questions)).containsEntry(SECRET, "ABSTAIN");
        ArgumentCaptor<Map<String, Object>> outputs = ArgumentCaptor.captor();
        verify(recorder).complete(any(), outputs.capture(), any(), isNull(), eq(200));
        assertThat(firstAnswer(outputs.getValue())).containsEntry("clientSelection", "ABSTAIN")
            .containsEntry("providerChoice", FIELD).containsEntry("confidence", 0.95);
        for (int status : List.of(200, 503)) {
            var failedRecorder = recorder();
            var failed = tracedClient(SECRET, failedRecorder, true);
            setHttp(failed, new FixedResponseHttpClient(SECRET, status));
            assertThatThrownBy(() -> failed.choose(state, questions)).isInstanceOf(ResolverException.class)
                .hasMessage("Jev 분석 응답을 사용할 수 없습니다");
            verify(failedRecorder).complete(any(), eq(Map.of("outcome", "UNAVAILABLE")), eq(Map.of()),
                eq(status == 200 ? "INVALID_RESPONSE_DATA" : "HTTP_ERROR"), eq(status));
        }
    }

    @Test
    void recordsTimeoutWithoutExportingTheTransportMessage() throws Exception {
        var recorder = recorder();
        var client = tracedClient("", recorder, true);
        var http = mock(HttpClient.class);
        when(http.sendAsync(any(HttpRequest.class),
            org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any()))
            .thenReturn(CompletableFuture.failedFuture(new java.net.http.HttpTimeoutException(SECRET)));
        setHttp(client, http);
        assertThatThrownBy(() -> client.choose("safe-state", questions())).isInstanceOf(ResolverException.class);
        verify(recorder).complete(any(), eq(Map.of("outcome", "UNAVAILABLE")), eq(Map.of()),
            eq("TIMEOUT"), isNull());
    }

    @Test
    void disabledTracingDoesNotSerializeProjectionOrUseRecorder() throws Exception {
        var recorder = mock(LangSmithTraceRecorder.class);
        var client = tracedClient(response("decision", 0.9, Map.of("candidate", 0.9, "ABSTAIN", 0.1), "candidate"), recorder, false);
        var reads = new AtomicInteger();
        assertThat(client.choose(new CountedState(reads), questions())).containsEntry("decision", "candidate");
        assertThat(reads.get()).isEqualTo(1);
        verifyNoInteractions(recorder);
    }

    private record CountedState(@com.fasterxml.jackson.annotation.JsonIgnore AtomicInteger reads) {
        @com.fasterxml.jackson.annotation.JsonProperty("label")
        public String label() { reads.incrementAndGet(); return "email"; }
    }

    private static Map<String, Object> firstAnswer(Map<String, Object> outputs) {
        Map<?, ?> answer = (Map<?, ?>) ((List<?>) outputs.get("answers")).getFirst();
        Map<String, Object> result = new LinkedHashMap<>();
        answer.forEach((key, value) -> result.put(String.class.cast(key), value));
        return result;
    }

    @Test
    void observesActualCallAndModelWithoutCountingOversizedUnsentPayload() throws Exception {
        var metrics = new com.careerform.monitoring.ExternalCallMetrics(new io.micrometer.core.instrument.simple.SimpleMeterRegistry(),
            Optional.of(new com.careerform.quality.service.QualityAiObserver()));
        var client = new JevClient("synthetic-key", "jev-test", 8000, 0.8, true, metrics, null, false, 2, null);
        setHttp(client, new FixedResponseHttpClient(response("decision", 0.9, Map.of(FIELD, 0.9, "ABSTAIN", 0.1)).replace(SECRET, "jev-test")));
        var questions = Map.of("decision", new JevClient.Choice("synthetic", Map.of(FIELD, "synthetic", "ABSTAIN", "synthetic")));
        try (var scope = com.careerform.quality.service.QualityScope.open()) {
            assertThat(client.choose(Map.of(), questions)).containsEntry("decision", FIELD);
            assertThat(scope.calls()).hasSize(1);
            assertThat(scope.calls().getFirst().modelVersion()).matches("[0-9a-f]{64}");
        }
        try (var scope = com.careerform.quality.service.QualityScope.open()) {
            assertThatThrownBy(() -> client.choose("x".repeat(2_000_001), questions)).isInstanceOf(ResolverException.class);
            assertThat(scope.calls()).isEmpty();
        }
    }

    private static LangSmithTraceRecorder recorder() {
        var recorder = mock(LangSmithTraceRecorder.class);
        when(recorder.begin(any(), any(), any(), any())).thenReturn(new LangSmithTraceRecorder.Trace(
            "trace", "jev", "fields", "jev-test", null, Instant.EPOCH, 0, Map.of()));
        return recorder;
    }

    private static String response(String id, double confidence, Map<String, Double> probabilities) {
        return response(id, confidence, probabilities, FIELD);
    }

    private static String response(String id, double confidence, Map<String, Double> probabilities, String choice) {
        return JsonMapper.builder().build().writeValueAsString(Map.of("model", SECRET, "answers",
            Map.of(id, Map.of("type", "choice", "choice", choice, "confidence", confidence, "probabilities", probabilities)),
            "usage", Map.of("input_tokens", 7, "output_tokens", 3)));
    }

    private static JevClient tracedClient(String body, LangSmithTraceRecorder recorder, boolean enabled) throws Exception {
        var client = new JevClient("synthetic-key", "jev-test", 8000, 0.8, true, null, recorder, enabled, 2, null);
        setHttp(client, new FixedResponseHttpClient(body));
        return client;
    }

    private static void setHttp(JevClient client, HttpClient http) throws Exception {
        Field field = JevClient.class.getDeclaredField("http");
        field.setAccessible(true);
        field.set(client, http);
    }

    @Test
    void rejectsDuplicateAndMissingChoiceResponsesWithoutMakingNetworkCalls() throws Exception {
        for (String body : List.of(
            """
                {"model":"jev-test","answers":{"decision":{"type":"choice","choice":"candidate","confidence":0.9,
                "probabilities":{"ABSTAIN":0.1,"candidate":0.9},"choice":"candidate"}},
                "usage":{"input_tokens":1,"output_tokens":1}}
                """,
            """
                {"model":"jev-test","answers":{},"usage":{"input_tokens":1,"output_tokens":1}}
                """
        )) {
            JevClient client = clientWith(body);

            assertThatThrownBy(() -> client.choose("safe-state", questions()))
                .isInstanceOf(ResolverException.class)
                .hasMessage("Jev 분석 응답을 사용할 수 없습니다");
        }
    }

    @Test
    void abstainsWhenTheChoiceConfidenceIsBelowTheConfiguredMinimum() throws Exception {
        JevClient client = clientWith("""
            {"model":"jev-test","answers":{"decision":{"type":"choice","choice":"candidate","confidence":0.79,
            "probabilities":{"ABSTAIN":0.1,"candidate":0.9}}},
            "usage":{"input_tokens":1,"output_tokens":1}}
            """);

        assertThat(client.choose("safe-state", questions()))
            .containsExactly(Map.entry("decision", JevClient.ABSTAIN));
    }

    @Test
    void answerReturnsProviderConfidenceAndProbabilitiesWithoutMinConfidenceCut() throws Exception {
        var http = new FixedResponseHttpClient(choiceBody(0.42, 0.6, 0.4));

        var answers = answerClient(http, new ArrayList<>()).answer("safe-state", questions());

        assertThat(answers).containsExactly(Map.entry("decision", new JevClient.Judgement(
            "candidate", 0.42, Map.of("candidate", 0.6, JevClient.ABSTAIN, 0.4))));
        assertThat(http.calls()).isEqualTo(1);
    }

    @Test
    void answerAcceptsProbabilitySumWithinFivePercent() throws Exception {
        for (double candidate : List.of(0.89, 0.87, 0.85, 0.95)) {
            var http = new FixedResponseHttpClient(choiceBody(0.9, candidate, 0.1));

            assertThat(answerClient(http, new ArrayList<>()).answer("safe-state", questions()).get("decision"))
                .isEqualTo(new JevClient.Judgement("candidate", 0.9,
                    Map.of("candidate", candidate, JevClient.ABSTAIN, 0.1)));
        }
    }

    @Test
    void answerRejectsProbabilitySumOutsideFivePercentWithDiagnostic(CapturedOutput output) throws Exception {
        for (double candidate : List.of(0.84, 0.8)) {
            var client = answerClient(new FixedResponseHttpClient(choiceBody(0.9, candidate, 0.1)), new ArrayList<>());

            assertThatThrownBy(() -> client.answer("safe-state", questions()))
                .isExactlyInstanceOf(ResolverException.class)
                .hasMessage("Jev 분석 응답을 사용할 수 없습니다");
        }
        assertThat(output.getOut().lines().filter(line -> line.contains("JEV_INVALID_RESPONSE reason=PROBABILITY_SUM")))
            .hasSize(2);
    }

    @Test
    void tokenLimitAttemptIsRecordedApartFromOtherHttpErrors() throws Exception {
        var http = new FixedResponseHttpClient(List.of(Map.entry(400, "{\"error_type\":\"max_tokens_exceeded\"}")));
        var seen = new ArrayList<com.careerform.monitoring.ModelCallRecording.Attempt>();

        assertThatThrownBy(() -> com.careerform.monitoring.ModelCallRecording.within(seen::add,
            () -> answerClient(http, new ArrayList<>()).answer("safe-state", questions())))
            .isInstanceOf(TokenLimitExceeded.class);

        assertThat(seen).singleElement().satisfies(attempt -> {
            assertThat(attempt.outcome()).isEqualTo(com.careerform.monitoring.ModelCallRecording.Outcome.TOKEN_LIMIT);
            assertThat(attempt.httpStatus()).isEqualTo(400);
        });
    }

    @Test
    void answerSurfacesTokenLimitWithoutLoggingTheProviderBody(CapturedOutput output) throws Exception {
        var http = new FixedResponseHttpClient(List.of(
            Map.entry(400, "{\"error_type\":\"max_tokens_exceeded\",\"detail\":\"" + SECRET + "\"}")));
        var sleeps = new ArrayList<Duration>();

        assertThatThrownBy(() -> answerClient(http, sleeps).answer("safe-state", questions()))
            .isInstanceOf(TokenLimitExceeded.class);

        assertThat(http.calls()).isEqualTo(1);
        assertThat(sleeps).isEmpty();
        assertThat(output).contains("JEV_UNAVAILABLE status=400 errorType=max_tokens_exceeded")
            .doesNotContain(SECRET);
    }

    @Test
    void answerLogsErrorTypeWithoutBodyForOtherHttpFailures(CapturedOutput output) throws Exception {
        for (var reply : List.of(
            Map.entry(503, "{\"error_type\":\"overloaded\",\"detail\":\"" + SECRET + "\"}"),
            Map.entry(400, SECRET))) {
            var http = new FixedResponseHttpClient(List.of(reply));

            assertThatThrownBy(() -> answerClient(http, new ArrayList<>()).answer("safe-state", questions()))
                .isExactlyInstanceOf(ResolverException.class);
            assertThat(http.calls()).isEqualTo(1);
        }
        assertThat(output).contains("JEV_UNAVAILABLE status=503 errorType=overloaded")
            .contains("JEV_UNAVAILABLE status=400 errorType=UNRECOGNIZED")
            .doesNotContain(SECRET);
    }

    @Test
    void answerRetriesRateLimitWithExponentialBackoffByDefault() throws Exception {
        var http = new FixedResponseHttpClient(List.of(
            Map.entry(429, "{}"), Map.entry(429, "{}"), Map.entry(200, choiceBody(0.9, 0.9, 0.1))));
        var sleeps = new ArrayList<Duration>();

        var answers = answerClient(http, sleeps).answer("safe-state", questions());

        assertThat(answers.get("decision").choice()).isEqualTo("candidate");
        assertThat(http.calls()).isEqualTo(3);
        assertThat(sleeps).containsExactly(Duration.ofMillis(500), Duration.ofMillis(1000));
    }

    @Test
    void answerBecomesUnavailableWhenRateLimitRetriesAreExhausted() throws Exception {
        var http = new FixedResponseHttpClient(List.of(
            Map.entry(429, "{}"), Map.entry(429, "{}"), Map.entry(429, "{}")));
        var sleeps = new ArrayList<Duration>();

        assertThatThrownBy(() -> answerClient(http, sleeps).answer("safe-state", questions()))
            .isExactlyInstanceOf(ResolverException.class)
            .hasMessage("Jev 분석 응답을 사용할 수 없습니다");

        assertThat(http.calls()).isEqualTo(3);
        assertThat(sleeps).containsExactly(Duration.ofMillis(500), Duration.ofMillis(1000));
    }

    @Test
    void answerUsesTheConfiguredRateLimitRetries() throws Exception {
        var http = new FixedResponseHttpClient(List.of(
            Map.entry(429, "{}"), Map.entry(200, choiceBody(0.9, 0.9, 0.1))));
        var sleeps = new ArrayList<Duration>();
        var client = new JevClient("synthetic-key", "jev-test", 8000, 0.8, true,
            (com.careerform.monitoring.ExternalCallMetrics) null, null, false, 0, null);
        setField(client, "http", http);
        setField(client, "sleeper", (JevClient.Sleeper) sleeps::add);

        assertThatThrownBy(() -> client.answer("safe-state", questions())).isInstanceOf(ResolverException.class);

        assertThat(http.calls()).isEqualTo(1);
        assertThat(sleeps).isEmpty();
    }

    @Test
    void chooseKeepsStrictProbabilitySumAndDoesNotRetryRateLimit() throws Exception {
        JevClient strict = clientWith(choiceBody(0.9, 0.87, 0.1));
        assertThatThrownBy(() -> strict.choose("safe-state", questions())).isInstanceOf(ResolverException.class);

        var http = new FixedResponseHttpClient(List.of(
            Map.entry(429, "{}"), Map.entry(200, choiceBody(0.9, 0.9, 0.1))));
        var sleeps = new ArrayList<Duration>();
        var client = answerClient(http, sleeps);
        assertThatThrownBy(() -> client.choose("safe-state", questions()))
            .isInstanceOf(ResolverException.class)
            .hasMessage("Jev 분석 응답을 사용할 수 없습니다");
        assertThat(http.calls()).isEqualTo(1);
        assertThat(sleeps).isEmpty();
    }

    @ParameterizedTest(name = "candidate={0} + ABSTAIN 0.1")
    @ValueSource(doubles = {0.89, 0.91})
    void chooseAcceptsProbabilitySumAtTheOnePercentBoundary(double candidate) throws Exception {
        JevClient client = clientWith(choiceBody(0.9, candidate, 0.1));

        assertThat(client.choose("safe-state", questions()))
            .containsExactly(Map.entry("decision", "candidate"));
    }

    @ParameterizedTest(name = "candidate={0} + ABSTAIN 0.1")
    @ValueSource(doubles = {0.889, 0.911})
    void chooseRejectsProbabilitySumJustOutsideTheOnePercentBoundary(double candidate) throws Exception {
        JevClient client = clientWith(choiceBody(0.9, candidate, 0.1));

        assertThatThrownBy(() -> client.choose("safe-state", questions()))
            .isExactlyInstanceOf(ResolverException.class)
            .hasMessage("Jev 분석 응답을 사용할 수 없습니다");
    }

    @Test
    void answerRecordsTimeTokensAndModelInsideRecordingScope() throws Exception {
        var http = new FixedResponseHttpClient(choiceBody(0.9, 0.9, 0.1));
        var seen = new ArrayList<com.careerform.monitoring.ModelCallRecording.Attempt>();

        var answers = com.careerform.monitoring.ModelCallRecording.within(seen::add,
            () -> answerClient(http, new ArrayList<>()).answer("safe-state", questions()));

        assertThat(answers.get("decision").choice()).isEqualTo("candidate");
        assertThat(seen).singleElement().satisfies(attempt -> {
            assertThat(attempt.provider()).isEqualTo("jev");
            assertThat(attempt.operation()).isEqualTo("answer");
            assertThat(attempt.httpStatus()).isEqualTo(200);
            assertThat(attempt.outcome()).isEqualTo(com.careerform.monitoring.ModelCallRecording.Outcome.SUCCESS);
            assertThat(attempt.inputTokens()).isEqualTo(1L);
            assertThat(attempt.outputTokens()).isEqualTo(1L);
            assertThat(attempt.observedModel()).isEqualTo("jev-test");
            assertThat(attempt.durationNanos()).isNotNegative();
        });
    }

    @Test
    void answerRecordsEachRateLimitAttemptWithUnknownTokens() throws Exception {
        var http = new FixedResponseHttpClient(List.of(
            Map.entry(429, "{}"), Map.entry(200, choiceBody(0.9, 0.9, 0.1))));
        var seen = new ArrayList<com.careerform.monitoring.ModelCallRecording.Attempt>();

        com.careerform.monitoring.ModelCallRecording.within(seen::add,
            () -> answerClient(http, new ArrayList<>()).answer("safe-state", questions()));

        assertThat(seen).hasSize(2);
        assertThat(seen.get(0).httpStatus()).isEqualTo(429);
        assertThat(seen.get(0).outcome()).isEqualTo(com.careerform.monitoring.ModelCallRecording.Outcome.HTTP_ERROR);
        assertThat(seen.get(0).inputTokens()).isNull();
        assertThat(seen.get(0).outputTokens()).isNull();
        assertThat(seen.get(1).outcome()).isEqualTo(com.careerform.monitoring.ModelCallRecording.Outcome.SUCCESS);
    }

    @Test
    void answerKeepsObservedUsageOfAnInvalidAnswer() throws Exception {
        var http = new FixedResponseHttpClient(choiceBody(0.9, 0.5, 0.1));
        var seen = new ArrayList<com.careerform.monitoring.ModelCallRecording.Attempt>();

        assertThatThrownBy(() -> com.careerform.monitoring.ModelCallRecording.within(seen::add,
            () -> answerClient(http, new ArrayList<>()).answer("safe-state", questions())))
            .isInstanceOf(ResolverException.class);

        assertThat(seen).singleElement().satisfies(attempt -> {
            assertThat(attempt.outcome()).isEqualTo(com.careerform.monitoring.ModelCallRecording.Outcome.INVALID_RESPONSE);
            assertThat(attempt.inputTokens()).isEqualTo(1L);
        });
    }

    @Test
    void chooseRecordsItsAttemptAndNothingIsRecordedOutsideScope() throws Exception {
        var seen = new ArrayList<com.careerform.monitoring.ModelCallRecording.Attempt>();
        JevClient client = clientWith(choiceBody(0.9, 0.9, 0.1));

        com.careerform.monitoring.ModelCallRecording.within(seen::add, () -> client.choose("safe-state", questions()));
        client.choose("safe-state", questions());

        assertThat(seen).singleElement().satisfies(attempt -> {
            assertThat(attempt.operation()).isEqualTo("choose");
            assertThat(attempt.outcome()).isEqualTo(com.careerform.monitoring.ModelCallRecording.Outcome.SUCCESS);
        });
    }

    private static String choiceBody(double confidence, double candidate, double abstain) {
        return "{\"model\":\"jev-test\",\"answers\":{\"decision\":{\"type\":\"choice\",\"choice\":\"candidate\","
            + "\"confidence\":" + confidence + ",\"probabilities\":{\"ABSTAIN\":" + abstain
            + ",\"candidate\":" + candidate + "}}},\"usage\":{\"input_tokens\":1,\"output_tokens\":1}}";
    }

    private static JevClient answerClient(HttpClient http, List<Duration> sleeps) throws Exception {
        JevClient client = new JevClient("synthetic-key", "jev-test", 8000, 0.8, true);
        setField(client, "http", http);
        setField(client, "sleeper", (JevClient.Sleeper) sleeps::add);
        return client;
    }

    private static void setField(JevClient client, String name, Object value) throws Exception {
        Field field = JevClient.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(client, value);
    }

    private static JevClient clientWith(String body) throws Exception {
        JevClient client = new JevClient("synthetic-key", "jev-test", 8000, 0.8, true);
        Field field = JevClient.class.getDeclaredField("http");
        field.setAccessible(true);
        field.set(client, new FixedResponseHttpClient(body));
        return client;
    }

    private static Map<String, JevClient.Choice> questions() {
        return Map.of("decision", new JevClient.Choice("choose safely", Map.of(
            JevClient.ABSTAIN, "abstain", "candidate", "candidate"
        )));
    }

    private static final class FixedResponseHttpClient extends HttpClient {
        private final List<Map.Entry<Integer, String>> replies;
        private final AtomicInteger calls = new AtomicInteger();

        private FixedResponseHttpClient(String body) { this(body, 200); }
        private FixedResponseHttpClient(String body, int status) {
            this(List.of(Map.entry(status, body)));
        }
        private FixedResponseHttpClient(List<Map.Entry<Integer, String>> replies) {
            this.replies = replies;
        }

        private int calls() { return calls.get(); }

        @Override public Optional<CookieHandler> cookieHandler() { return Optional.empty(); }
        @Override public Optional<Duration> connectTimeout() { return Optional.empty(); }
        @Override public Redirect followRedirects() { return Redirect.NEVER; }
        @Override public Optional<ProxySelector> proxy() { return Optional.empty(); }
        @Override public SSLContext sslContext() { throw new UnsupportedOperationException(); }
        @Override public SSLParameters sslParameters() { throw new UnsupportedOperationException(); }
        @Override public Optional<Authenticator> authenticator() { return Optional.empty(); }
        @Override public Version version() { return Version.HTTP_1_1; }
        @Override public Optional<Executor> executor() { return Optional.empty(); }
        @Override public <T> HttpResponse<T> send(HttpRequest request, HttpResponse.BodyHandler<T> handler) {
            throw new UnsupportedOperationException();
        }
        @Override public <T> CompletableFuture<HttpResponse<T>> sendAsync(HttpRequest request,
            HttpResponse.BodyHandler<T> handler) {
            var reply = replies.get(Math.min(calls.getAndIncrement(), replies.size() - 1));
            return CompletableFuture.completedFuture(response(request, (T) reply.getValue(), reply.getKey()));
        }
        @Override public <T> CompletableFuture<HttpResponse<T>> sendAsync(HttpRequest request,
            HttpResponse.BodyHandler<T> handler,
            HttpResponse.PushPromiseHandler<T> pushPromiseHandler) {
            throw new UnsupportedOperationException();
        }
        @Override public WebSocket.Builder newWebSocketBuilder() {
            throw new UnsupportedOperationException();
        }

        private static <T> HttpResponse<T> response(HttpRequest request, T body, int status) {
            return new HttpResponse<>() {
                @Override public int statusCode() { return status; }
                @Override public HttpRequest request() { return request; }
                @Override public Optional<HttpResponse<T>> previousResponse() { return Optional.empty(); }
                @Override public HttpHeaders headers() { return HttpHeaders.of(Map.of(), (a, b) -> true); }
                @Override public T body() { return body; }
                @Override public Optional<javax.net.ssl.SSLSession> sslSession() { return Optional.empty(); }
                @Override public URI uri() { return request.uri(); }
                @Override public Version version() { return Version.HTTP_1_1; }
            };
        }
    }
}
