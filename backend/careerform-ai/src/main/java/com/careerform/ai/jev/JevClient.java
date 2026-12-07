package com.careerform.ai.jev;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.core.json.JsonFactory;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.json.JsonMapper;

import com.careerform.ai.jev.JevCallTracing.Trace;
import com.careerform.ai.jev.JevExchange.Call;
import com.careerform.ai.jev.JevExchange.Request;
import com.careerform.ai.jev.JevExchange.Response;
import com.careerform.ai.jev.JevExchange.Sent;
import com.careerform.ai.model.AnalysisFailedException;
import com.careerform.ai.model.TokenLimitExceededException;
import com.careerform.ai.observation.ModelCallObserver;
import com.careerform.ai.observation.ModelCallRecording.Outcome;
import com.careerform.ai.observation.Timeouts;
import com.careerform.ai.policy.RetryPolicy;

/**
 * JEV typed-question API 클라이언트. 전송, 응답 검증, 429 재시도, 토큰 한도 판별을 맡는다.
 * 지표와 추적은 {@link ModelCallObserver}와 {@link JevCallTracing}으로 앱에 넘긴다.
 */
public final class JevClient {
    public static final String ABSTAIN = "ABSTAIN";

    private static final Logger log = LoggerFactory.getLogger(JevClient.class);
    private static final URI ENDPOINT = URI.create("https://api.typesafe.ai/v1/systemone");

    // 공급자가 공식으로 정한 규칙만 상수로 둔다. 나머지 한도와 재시도 방식은 JevSettings로 받는다.
    /** Choice 질문 하나의 보기 수 상한. 공식 스키마의 {@code criteria maxProperties}다. */
    private static final int MAX_OPTIONS_PER_QUESTION = 255;
    /** 요청 본문 상한 32 MiB. 넘으면 공급자가 413으로 거절한다. */
    private static final int MAX_REQUEST_BYTES = 32 * 1024 * 1024;
    /** 입력이 모델 문맥 길이를 넘었다는 400 응답의 오류 이름. 공식 문서에는 400 설명에 괄호로만 나온다. */
    private static final String TOKEN_LIMIT_ERROR = "max_tokens_exceeded";
    /** 오류 응답에서 오류 이름만 읽는다. {@code error_type} 필드는 공식 문서에 없고 실제 응답 모양을 따른다. */
    private static final Pattern ERROR_TYPE = Pattern.compile("\"error_type\"\\s*:\\s*\"([a-z_]{1,64})\"");

    private final String apiKey;
    private final String model;
    private final int timeoutMs;
    private final boolean dataPolicyReviewed;
    private final RetryPolicy rateLimitRetry;
    private final Integer maxResponseChars;
    private final JevResponseReader reader;
    private final JevCallRecorder recorder;
    private final JevCallTracing tracing;
    private final JsonMapper mapper = strictMapper();
    private final HttpClient http;
    private final Sleeper sleeper = Thread::sleep;

    public JevClient(JevSettings settings, ModelCallObserver observer, JevCallTracing tracing) {
        validateConfiguration(settings);
        this.apiKey = settings.apiKey();
        this.model = settings.model();
        this.timeoutMs = settings.timeoutMs();
        this.dataPolicyReviewed = settings.dataPolicyReviewed();
        this.rateLimitRetry = settings.rateLimitRetry();
        this.maxResponseChars = settings.maxResponseChars();
        this.reader = new JevResponseReader(settings.minConfidence());
        this.recorder = new JevCallRecorder(observer == null ? ModelCallObserver.NONE : observer);
        this.tracing = tracing == null ? JevCallTracing.NONE : tracing;
        HttpClient.Builder builder = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER);
        if (settings.connectTimeoutMs() != null) {
            builder.connectTimeout(Duration.ofMillis(settings.connectTimeoutMs()));
        }
        this.http = builder.build();
    }

    /** 질문마다 확신할 수 있는 선택지 하나를 고른다. 확신하지 못한 질문은 {@link #ABSTAIN}이다. */
    public Map<String, String> choose(Object state, Map<String, Choice> questions) {
        if (questions.isEmpty()) {
            return Map.of();
        }
        requireAnswerable(questions);
        Call call = new Call();
        Trace trace = tracing.beginChoose(state, questions);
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
            trace.completeChoose(call.output, selected, null, null, call.httpStatus);
            recorder.recordMetrics(call, null);
            JevCallRecorder.finishAttempt("choose", call, true);
            return Map.copyOf(selected);
        } catch (RuntimeException exception) {
            JevCallRecorder.finishAttempt("choose", call, false);
            trace.completeChoose(null, Map.of(), exception, failureDiagnostic(exception, call.httpStatus),
                call.httpStatus);
            recorder.recordMetrics(call, exception);
            throw unavailable();
        }
    }

    /**
     * 객관식 답을 그대로 받는다. 공급자의 choice·confidence·probabilities를 min-confidence 컷 없이 그대로 반환한다.
     * 확률 합 허용 오차 0.05, 429 지수 백오프 재시도, 토큰 한도 예외는 이 경로에만 적용한다.
     */
    public Map<String, Judgement> answer(Object state, Map<String, Choice> questions) {
        if (questions.isEmpty()) {
            return Map.of();
        }
        requireAnswerable(questions);
        Call call = new Call();
        Trace trace = tracing.beginAnswer(state, questions);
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
            trace.completeAnswer(call.output, judgements, null, null, call.httpStatus);
            return Map.copyOf(judgements);
        } catch (RuntimeException exception) {
            JevCallRecorder.finishAttempt("answer", call, false);
            recorder.recordMetrics(call, exception);
            trace.completeAnswer(call.output, Map.of(), exception, failureDiagnostic(exception, call.httpStatus),
                call.httpStatus);
            if (exception instanceof TokenLimitExceededException tokenLimit) {
                throw tokenLimit;
            }
            throw unavailable();
        }
    }

    /** 요청에 쓰는 모델 이름. */
    public String model() {
        return model;
    }

    // ---- 요청 -------------------------------------------------------------------------------------------------

    /** 데이터 정책 검토 전이거나, 보기가 공급자 상한을 넘거나, 기권 선택지가 없는 질문이 있으면 보내지 않는다. */
    private void requireAnswerable(Map<String, Choice> questions) {
        if (!dataPolicyReviewed
            || questions.values().stream().anyMatch(JevClient::unanswerable)) {
            throw unavailable();
        }
    }

    private static boolean unanswerable(Choice question) {
        return question.criteria().size() > MAX_OPTIONS_PER_QUESTION || !question.criteria().containsKey(ABSTAIN);
    }

    private HttpRequest request(Object state, Map<String, Choice> questions) {
        String json = mapper.writeValueAsString(new Request(state, model, questions));
        if (json.getBytes(StandardCharsets.UTF_8).length > MAX_REQUEST_BYTES) {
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

    /** 429에만 재시도 정책대로 다시 보낸다. 입력 토큰 초과(400)는 {@link TokenLimitExceededException}로 알린다. */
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
                throw new TokenLimitExceededException();
            }
            Optional<Duration> delay = response.statusCode() == 429
                ? rateLimitRetry.delayBefore(attempt)
                : Optional.empty();
            if (delay.isEmpty()) {
                throw unavailable();
            }
            backOff(delay.get());
        }
    }

    private void backOff(Duration delay) {
        try {
            sleeper.sleep(delay);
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
            Outcome outcome = Timeouts.isTimeout(exception)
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

    /** 응답 크기 상한을 설정했을 때만 본다. 공급자는 응답 크기를 정하지 않는다. */
    private boolean tooLarge(Sent sent) {
        return maxResponseChars != null && sent.response().body().length() > maxResponseChars;
    }

    private Response parse(Sent sent) {
        return mapper.readValue(sent.response().body(), Response.class);
    }

    // ---- 구성 -------------------------------------------------------------------------------------------------

    /** 값이 말이 되는지만 본다. 앱이 정할 상한은 두지 않는다. */
    private static void validateConfiguration(JevSettings settings) {
        boolean valid = settings != null
            && settings.apiKey() != null && !settings.apiKey().isBlank()
            && settings.model() != null && !settings.model().isBlank()
            && settings.timeoutMs() >= 1
            && Double.isFinite(settings.minConfidence())
            && settings.minConfidence() >= 0 && settings.minConfidence() <= 1
            && settings.rateLimitRetry() != null
            && (settings.connectTimeoutMs() == null || settings.connectTimeoutMs() >= 1)
            && (settings.maxResponseChars() == null || settings.maxResponseChars() >= 1);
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

    /** 실패 원인을 추적에 남길 닫힌 어휘로 분류한다. 예외 메시지와 응답 본문은 쓰지 않는다. */
    static String failureDiagnostic(RuntimeException failure, Integer httpStatus) {
        if (failure instanceof TokenLimitExceededException) {
            return "TOKEN_LIMIT";
        }
        if (Timeouts.isTimeout(failure)) {
            return "TIMEOUT";
        }
        if (httpStatus == null) {
            return "CONNECTION_NETWORK";
        }
        return httpStatus != 200 ? "HTTP_ERROR" : "INVALID_RESPONSE_DATA";
    }

    public static AnalysisFailedException unavailable() {
        return new AnalysisFailedException("Jev 분석 응답을 사용할 수 없습니다");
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
