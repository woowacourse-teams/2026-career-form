package com.careerform.formanalysis.infrastructure.ai.jev.client;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Component;

import tools.jackson.core.StreamReadFeature;
import tools.jackson.core.json.JsonFactory;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.json.JsonMapper;

import com.careerform.formanalysis.config.InteractionProviderConditions;
import com.careerform.formanalysis.config.LocalLlmDiagnostics;
import com.careerform.formanalysis.exception.ResolverException;
import com.careerform.formanalysis.exception.TokenLimitExceeded;
import com.careerform.formanalysis.infrastructure.ai.jev.client.JevCallTracer.Traced;
import com.careerform.formanalysis.infrastructure.ai.jev.client.JevWire.Call;
import com.careerform.formanalysis.infrastructure.ai.jev.client.JevWire.Request;
import com.careerform.formanalysis.infrastructure.ai.jev.client.JevWire.Response;
import com.careerform.formanalysis.infrastructure.ai.jev.client.JevWire.Sent;
import com.careerform.monitoring.ExternalCallMetrics;
import com.careerform.monitoring.ModelCallRecording.Outcome;
import com.careerform.monitoring.tracing.LangSmithTraceRecorder;

@Component
@Conditional(InteractionProviderConditions.JevClient.class)
public final class JevClient {
    public static final String ABSTAIN = "ABSTAIN";

    private static final Logger log = LoggerFactory.getLogger(JevClient.class);
    private static final URI ENDPOINT = URI.create("https://api.typesafe.ai/v1/systemone");
    private static final int MAX_TIMEOUT_MS = 8000;
    private static final int MAX_CONNECT_TIMEOUT_MS = 4000;
    private static final int MAX_QUESTIONS = 128;
    private static final int MAX_OPTIONS_PER_QUESTION = 255;
    /** 요청은 UTF-8 바이트 수, 응답은 문자 수로 잰다. */
    private static final int MAX_PAYLOAD = 2_000_000;
    private static final int DEFAULT_RATE_LIMIT_RETRIES = 2;
    private static final int MAX_RATE_LIMIT_RETRIES = 5;
    private static final Duration RATE_LIMIT_BACKOFF = Duration.ofMillis(500);
    private static final String TOKEN_LIMIT_ERROR = "max_tokens_exceeded";
    private static final Pattern ERROR_TYPE = Pattern.compile("\"error_type\"\\s*:\\s*\"([a-z_]{1,64})\"");

    private final String apiKey;
    private final String model;
    private final int timeoutMs;
    private final boolean dataPolicyReviewed;
    private final int rateLimitRetries;
    private final JevResponseReader reader;
    private final JevCallRecorder recorder;
    private final JevCallTracer tracer;
    private final JsonMapper mapper = strictMapper();
    private final HttpClient http;
    private final Sleeper sleeper = Thread::sleep;

    /** 지표·트레이스·진단 없이 기본 재시도 횟수로 만든다. */
    public JevClient(String apiKey, String model, int timeoutMs, double minConfidence, boolean dataPolicyReviewed) {
        this(apiKey, model, timeoutMs, minConfidence, dataPolicyReviewed,
            (ExternalCallMetrics) null, null, false, DEFAULT_RATE_LIMIT_RETRIES, null);
    }

    @Autowired
    public JevClient(
        @Value("${career-form.analysis.jev.api-key:}") String apiKey,
        @Value("${career-form.analysis.jev.model:jev-latest}") String model,
        @Value("${career-form.analysis.jev.timeout-ms:8000}") int timeoutMs,
        @Value("${career-form.analysis.jev.min-confidence:0.8}") double minConfidence,
        @Value("${career-form.analysis.jev.data-policy-reviewed:false}") boolean dataPolicyReviewed,
        ObjectProvider<ExternalCallMetrics> metrics,
        ObjectProvider<LangSmithTraceRecorder> traces,
        @Value("${career-form.tracing.langsmith.enabled:false}") boolean tracingEnabled,
        @Value("${career-form.analysis.jev.rate-limit-retries:2}") int rateLimitRetries,
        ObjectProvider<LocalLlmDiagnostics> localDiagnostics
    ) {
        this(
            apiKey,
            model,
            timeoutMs,
            minConfidence,
            dataPolicyReviewed,
            metrics.getIfAvailable(),
            traces.getIfAvailable(),
            tracingEnabled,
            rateLimitRetries,
            localDiagnostics.getIfAvailable()
        );
    }

    public JevClient(
        String apiKey,
        String model,
        int timeoutMs,
        double minConfidence,
        boolean dataPolicyReviewed,
        ExternalCallMetrics metrics,
        LangSmithTraceRecorder traces,
        boolean tracingEnabled,
        int rateLimitRetries,
        LocalLlmDiagnostics localDiagnostics
    ) {
        validateConfiguration(apiKey, model, timeoutMs, minConfidence, rateLimitRetries);
        this.apiKey = apiKey;
        this.model = model;
        this.timeoutMs = timeoutMs;
        this.dataPolicyReviewed = dataPolicyReviewed;
        this.rateLimitRetries = rateLimitRetries;
        this.reader = new JevResponseReader(minConfidence);
        this.recorder = new JevCallRecorder(metrics, localDiagnostics);
        this.tracer = new JevCallTracer(traces, tracingEnabled, model, minConfidence);
        this.http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofMillis(Math.min(timeoutMs, MAX_CONNECT_TIMEOUT_MS)))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();
    }

    /** 요청에 쓰는 모델 이름. */
    public String model() {
        return model;
    }

    /** 질문마다 확신할 수 있는 선택지 하나를 고른다. 확신하지 못한 질문은 {@link #ABSTAIN}이다. */
    public Map<String, String> choose(Object state, Map<String, Choice> questions) {
        if (questions.isEmpty()) {
            return Map.of();
        }
        requireAnswerable(questions);
        Call call = new Call();
        Traced<JevTraceProjection> trace = tracer.beginTrace(
            () -> JevTraceProjection.create(state, questions),
            JevTraceProjection::stage,
            JevTraceProjection::inputs
        );
        try {
            HttpRequest request = request(state, questions);
            recorder.markCalled(call, state);
            call.sent = send(request, "choose");
            call.httpStatus = call.sent.response().statusCode();
            if (call.httpStatus != 200 || tooLarge(call.sent)) {
                throw unavailable();
            }
            call.output = parse(call.sent);
            if (!reader.validEnvelope(call.output, questions)) {
                throw unavailable();
            }
            Map<String, String> selected = reader.select(call.output, questions);
            tracer.completeChooseTrace(trace, call.output, selected, call.httpStatus, null);
            recorder.recordMetrics(call, null);
            JevCallRecorder.finishAttempt("choose", call, true);
            return Map.copyOf(selected);
        } catch (RuntimeException exception) {
            JevCallRecorder.finishAttempt("choose", call, false);
            tracer.completeChooseTrace(trace, null, Map.of(), call.httpStatus, exception);
            recorder.recordMetrics(call, exception);
            throw unavailable();
        }
    }

    /**
     * 범용 분석 전용 호출. 공급자의 choice·confidence·probabilities를 min-confidence 컷 없이 그대로 반환한다.
     * 확률 합 허용 오차 0.05, 429 지수 백오프 재시도, 토큰 한도 예외는 이 경로에만 적용한다.
     */
    public Map<String, Judgement> answer(Object state, Map<String, Choice> questions) {
        if (questions.isEmpty()) {
            return Map.of();
        }
        requireAnswerable(questions);
        Call call = new Call();
        Traced<JevAnswerTraceProjection> trace = tracer.beginTrace(
            () -> new JevAnswerTraceProjection(state, questions),
            JevAnswerTraceProjection::stage,
            JevAnswerTraceProjection::inputs
        );
        try {
            HttpRequest request = request(state, questions);
            recorder.markCalled(call, state);
            call.sent = sendWithRateLimitRetries(request, status -> call.httpStatus = status);
            if (tooLarge(call.sent)) {
                throw unavailable();
            }
            call.output = parse(call.sent);
            if (!reader.validEnvelope(call.output, questions)) {
                throw JevResponseReader.invalid("ENVELOPE");
            }
            Map<String, Judgement> judgements = reader.judgements(call.output, questions);
            recorder.recordMetrics(call, null);
            JevCallRecorder.finishAttempt("answer", call, true);
            tracer.completeAnswerTrace(trace, call.output, judgements, call.httpStatus, null);
            return Map.copyOf(judgements);
        } catch (RuntimeException exception) {
            JevCallRecorder.finishAttempt("answer", call, false);
            recorder.recordMetrics(call, exception);
            tracer.completeAnswerTrace(trace, call.output, Map.of(), call.httpStatus, exception);
            if (exception instanceof TokenLimitExceeded tokenLimit) {
                throw tokenLimit;
            }
            throw unavailable();
        }
    }

    // ---- 요청 -------------------------------------------------------------------------------------------------

    /** 데이터 정책 검토 전이거나, 질문·선택지가 너무 많거나, 기권 선택지가 없는 질문이 있으면 보내지 않는다. */
    private void requireAnswerable(Map<String, Choice> questions) {
        if (!dataPolicyReviewed
            || questions.size() > MAX_QUESTIONS
            || questions.values().stream().anyMatch(JevClient::unanswerable)) {
            throw unavailable();
        }
    }

    private static boolean unanswerable(Choice question) {
        return question.criteria().size() > MAX_OPTIONS_PER_QUESTION || !question.criteria().containsKey(ABSTAIN);
    }

    private HttpRequest request(Object state, Map<String, Choice> questions) {
        String json = mapper.writeValueAsString(new Request(state, model, questions));
        if (json.getBytes(StandardCharsets.UTF_8).length > MAX_PAYLOAD) {
            throw unavailable();
        }
        return HttpRequest.newBuilder(ENDPOINT)
            .timeout(Duration.ofMillis(timeoutMs))
            .header("Authorization", "Bearer " + apiKey)
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8))
            .build();
    }

    // ---- 전송 -------------------------------------------------------------------------------------------------

    /** 429에만 지수 백오프로 다시 보낸다. 입력 토큰 초과(400)는 {@link TokenLimitExceeded}로 알린다. */
    private Sent sendWithRateLimitRetries(HttpRequest request, Consumer<Integer> observeStatus) {
        for (int attempt = 0; ; attempt++) {
            observeStatus.accept(null);
            Sent sent = send(request, "answer");
            HttpResponse<String> response = sent.response();
            observeStatus.accept(response.statusCode());
            if (response.statusCode() == 200) {
                return sent;
            }
            String errorType = errorType(response.body());
            log.warn("JEV_UNAVAILABLE status={} errorType={} attempt={}", response.statusCode(), errorType, attempt + 1);
            if (response.statusCode() == 400 && TOKEN_LIMIT_ERROR.equals(errorType)) {
                throw new TokenLimitExceeded();
            }
            if (response.statusCode() != 429 || attempt >= rateLimitRetries) {
                throw unavailable();
            }
            backOff(attempt);
        }
    }

    private void backOff(int attempt) {
        try {
            sleeper.sleep(RATE_LIMIT_BACKOFF.multipliedBy(1L << attempt));
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw unavailable();
        }
    }

    /**
     * HTTP 시도 하나를 보내고 전송 직전부터 전체 응답 수신까지의 시간을 잰다.
     * 200이 아닌 응답과 전송 실패는 여기서 기록하고, 200 응답은 해석 뒤 {@link #finishAttempt}가 기록한다.
     */
    private Sent send(HttpRequest request, String operation) {
        long started = System.nanoTime();
        CompletableFuture<HttpResponse<String>> pending =
            http.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        HttpResponse<String> response;
        try {
            response = pending.copy().orTimeout(timeoutMs, TimeUnit.MILLISECONDS).join();
        } catch (RuntimeException exception) {
            Outcome outcome = ExternalCallMetrics.isTimeout(exception)
                ? Outcome.TIMEOUT
                : Outcome.NETWORK_ERROR;
            JevCallRecorder.recordAttempt(operation, System.nanoTime() - started, null, outcome, null, null, null);
            throw exception;
        } finally {
            if (!pending.isDone()) {
                pending.cancel(true);
            }
        }
        Sent sent = new Sent(response, System.nanoTime() - started);
        if (response.statusCode() != 200) {
            Outcome outcome = isTokenLimit(response)
                ? Outcome.TOKEN_LIMIT
                : Outcome.HTTP_ERROR;
            JevCallRecorder.recordAttempt(operation, sent.durationNanos(), response.statusCode(), outcome, null, null, null);
        }
        return sent;
    }

    private static boolean isTokenLimit(HttpResponse<String> response) {
        return response.statusCode() == 400 && TOKEN_LIMIT_ERROR.equals(errorType(response.body()));
    }

    /** 응답 본문은 기록하지 않고 닫힌 문자 집합의 error_type만 진단에 사용한다. */
    private static String errorType(String body) {
        if (body == null) {
            return "NONE";
        }
        Matcher matcher = ERROR_TYPE.matcher(body.length() > 4096 ? body.substring(0, 4096) : body);
        return matcher.find() ? matcher.group(1) : "UNRECOGNIZED";
    }

    private static boolean tooLarge(Sent sent) {
        return sent.response().body().length() > MAX_PAYLOAD;
    }

    private Response parse(Sent sent) {
        return mapper.readValue(sent.response().body(), Response.class);
    }

    // ---- 구성 -------------------------------------------------------------------------------------------------

    private static void validateConfiguration(
        String apiKey,
        String model,
        int timeoutMs,
        double minConfidence,
        int rateLimitRetries
    ) {
        boolean valid = !apiKey.isBlank()
            && !model.isBlank()
            && timeoutMs >= 1 && timeoutMs <= MAX_TIMEOUT_MS
            && Double.isFinite(minConfidence) && minConfidence >= 0 && minConfidence <= 1
            && rateLimitRetries >= 0 && rateLimitRetries <= MAX_RATE_LIMIT_RETRIES;
        if (!valid) {
            throw new IllegalStateException("Invalid Jev configuration");
        }
    }

    /** 중복 키, 남는 토큰, 모르는 필드, 문자열↔숫자 강제 변환을 모두 거부한다. */
    private static JsonMapper strictMapper() {
        return JsonMapper.builder(JsonFactory.builder().enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).build())
            .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();
    }

    public static ResolverException unavailable() {
        return new ResolverException("Jev 분석 응답을 사용할 수 없습니다");
    }

    // ---- 타입 -------------------------------------------------------------------------------------------------

    public record Choice(String type, String instructions, Map<String, String> criteria) {
        public Choice(String instructions, Map<String, String> criteria) {
            this("choice", instructions, Map.copyOf(criteria));
        }

        public static Choice of(String instructions, Map<String, String> criteria) {
            return new Choice(instructions, criteria);
        }
    }

    public record Judgement(String choice, double confidence, Map<String, Double> probabilities) {
        public Judgement {
            probabilities = Map.copyOf(probabilities);
        }
    }

    @FunctionalInterface
    public interface Sleeper {
        void sleep(Duration delay) throws InterruptedException;
    }

}
