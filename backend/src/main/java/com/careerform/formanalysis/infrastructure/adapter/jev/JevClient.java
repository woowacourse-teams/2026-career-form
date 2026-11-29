package com.careerform.formanalysis.infrastructure.adapter.jev;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.fasterxml.jackson.annotation.JsonProperty;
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

import com.careerform.formanalysis.exception.ResolverException;
import com.careerform.formanalysis.exception.TokenLimitExceeded;
import com.careerform.formanalysis.infrastructure.InteractionProviderConditions;
import com.careerform.formanalysis.infrastructure.LocalLlmDiagnostics;
import com.careerform.monitoring.ExternalCallMetrics;
import com.careerform.monitoring.ExternalCallObserver;
import com.careerform.monitoring.ModelCallRecording;
import com.careerform.monitoring.tracing.LangSmithTraceRecorder;

/**
 * JEV 선택 API 클라이언트. 두 진입점이 같은 요청 형식을 쓰고 응답 처리만 다르다.
 * <ul>
 *   <li>{@link #choose}: 확신도 기준을 넘고 확률이 단독 최고인 선택지만 고르고 나머지는 기권으로 바꾼다. 재시도하지 않는다.</li>
 *   <li>{@link #answer}: 공급자 판단을 그대로 돌려준다. 429는 지수 백오프로 재시도하고 입력 토큰 초과는 따로 알린다.</li>
 * </ul>
 */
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
    private static final double CHOOSE_PROBABILITY_SUM_TOLERANCE = 0.01;
    private static final double ANSWER_PROBABILITY_SUM_TOLERANCE = 0.05;
    /** 0.95·1.05 같은 허용 경계가 이진 부동소수점 오차(약 4e-17)로 거부되지 않게 하는 여유다. */
    private static final double PROBABILITY_SUM_EPSILON = 1e-9;
    private static final String TOKEN_LIMIT_ERROR = "max_tokens_exceeded";
    private static final Pattern ERROR_TYPE = Pattern.compile("\"error_type\"\\s*:\\s*\"([a-z_]{1,64})\"");

    private final String apiKey;
    private final String model;
    private final int timeoutMs;
    private final double minConfidence;
    private final boolean dataPolicyReviewed;
    private final int rateLimitRetries;
    private final ExternalCallMetrics metrics;
    private final LangSmithTraceRecorder traces;
    private final boolean tracingEnabled;
    private final LocalLlmDiagnostics localDiagnostics;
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

    JevClient(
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
        this.minConfidence = minConfidence;
        this.dataPolicyReviewed = dataPolicyReviewed;
        this.rateLimitRetries = rateLimitRetries;
        this.metrics = metrics;
        this.traces = traces;
        this.tracingEnabled = tracingEnabled;
        this.localDiagnostics = localDiagnostics;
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
        Traced<JevTraceProjection> trace = beginTrace(
            () -> JevTraceProjection.create(state, questions),
            JevTraceProjection::stage,
            JevTraceProjection::inputs
        );
        try {
            HttpRequest request = request(state, questions);
            markCalled(call, state);
            call.sent = send(request, "choose");
            call.httpStatus = call.sent.response().statusCode();
            if (call.httpStatus != 200 || tooLarge(call.sent)) {
                throw unavailable();
            }
            call.output = parse(call.sent);
            if (!validEnvelope(call.output, questions)) {
                throw unavailable();
            }
            Map<String, String> selected = select(call.output, questions);
            completeChooseTrace(trace, call.output, selected, call.httpStatus, null);
            recordMetrics(call, null);
            finishAttempt("choose", call, true);
            return Map.copyOf(selected);
        } catch (RuntimeException exception) {
            finishAttempt("choose", call, false);
            completeChooseTrace(trace, null, Map.of(), call.httpStatus, exception);
            recordMetrics(call, exception);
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
        Traced<JevAnswerTraceProjection> trace = beginTrace(
            () -> new JevAnswerTraceProjection(state, questions),
            JevAnswerTraceProjection::stage,
            JevAnswerTraceProjection::inputs
        );
        try {
            HttpRequest request = request(state, questions);
            markCalled(call, state);
            call.sent = sendWithRateLimitRetries(request, status -> call.httpStatus = status);
            if (tooLarge(call.sent)) {
                throw unavailable();
            }
            call.output = parse(call.sent);
            if (!validEnvelope(call.output, questions)) {
                throw invalid("ENVELOPE");
            }
            Map<String, Judgement> judgements = judgements(call.output, questions);
            recordMetrics(call, null);
            finishAttempt("answer", call, true);
            completeAnswerTrace(trace, call.output, judgements, call.httpStatus, null);
            return Map.copyOf(judgements);
        } catch (RuntimeException exception) {
            finishAttempt("answer", call, false);
            recordMetrics(call, exception);
            completeAnswerTrace(trace, call.output, Map.of(), call.httpStatus, exception);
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

    private void markCalled(Call call, Object state) {
        if (localDiagnostics != null) {
            localDiagnostics.start("jev", state.getClass().getSimpleName());
        }
        call.called = true;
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
            ModelCallRecording.Outcome outcome = ExternalCallMetrics.isTimeout(exception)
                ? ModelCallRecording.Outcome.TIMEOUT
                : ModelCallRecording.Outcome.NETWORK_ERROR;
            recordAttempt(operation, System.nanoTime() - started, null, outcome, null, null, null);
            throw exception;
        } finally {
            if (!pending.isDone()) {
                pending.cancel(true);
            }
        }
        Sent sent = new Sent(response, System.nanoTime() - started);
        if (response.statusCode() != 200) {
            ModelCallRecording.Outcome outcome = isTokenLimit(response)
                ? ModelCallRecording.Outcome.TOKEN_LIMIT
                : ModelCallRecording.Outcome.HTTP_ERROR;
            recordAttempt(operation, sent.durationNanos(), response.statusCode(), outcome, null, null, null);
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

    // ---- 응답 해석 ----------------------------------------------------------------------------------------------

    private static boolean tooLarge(Sent sent) {
        return sent.response().body().length() > MAX_PAYLOAD;
    }

    private Response parse(Sent sent) {
        return mapper.readValue(sent.response().body(), Response.class);
    }

    /** 모델 이름, 질문 전체에 대한 답, 0 이상의 토큰 사용량이 모두 있어야 한다. */
    private static boolean validEnvelope(Response output, Map<String, Choice> questions) {
        return output.model() != null
            && !output.model().isBlank()
            && output.answers() != null
            && output.answers().keySet().equals(questions.keySet())
            && output.usage() != null
            && output.usage().inputTokens() != null
            && output.usage().outputTokens() != null
            && output.usage().inputTokens() >= 0
            && output.usage().outputTokens() >= 0;
    }

    /** 고른 선택지와 확률 목록이 질문의 선택지와 맞고 모든 값이 0~1 사이여야 한다. 확률 합은 따로 본다. */
    private static boolean validAnswer(Answer answer, Choice question) {
        return answer != null
            && "choice".equals(answer.type())
            && answer.choice() != null
            && question.criteria().containsKey(answer.choice())
            && answer.probabilities() != null
            && answer.probabilities().keySet().equals(question.criteria().keySet())
            && answer.confidence() != null
            && validProbability(answer.confidence())
            && answer.probabilities().values().stream().allMatch(p -> p != null && validProbability(p));
    }

    private static double probabilitySum(Answer answer) {
        return answer.probabilities().values().stream().mapToDouble(Double::doubleValue).sum();
    }

    private static boolean sumsToOne(double sum, double tolerance) {
        return Math.abs(sum - 1) <= tolerance + PROBABILITY_SUM_EPSILON;
    }

    private static boolean validProbability(double value) {
        return Double.isFinite(value) && value >= 0 && value <= 1;
    }

    private Map<String, String> select(Response output, Map<String, Choice> questions) {
        Map<String, String> selected = new LinkedHashMap<>();
        for (Map.Entry<String, Choice> entry : questions.entrySet()) {
            Answer answer = output.answers().get(entry.getKey());
            if (!validAnswer(answer, entry.getValue()) || !sumsToOne(probabilitySum(answer), CHOOSE_PROBABILITY_SUM_TOLERANCE)) {
                throw unavailable();
            }
            String choice = confidentChoiceOrAbstain(answer);
            selected.put(entry.getKey(), choice);
            log.info(
                "[JEV] 분류 결과 question={} choice={} confidence={} selected={} probabilities={}",
                entry.getKey(),
                answer.choice(),
                answer.confidence(),
                choice,
                answer.probabilities()
            );
        }
        return selected;
    }

    /** 고른 선택지의 확률이 단독 최고이고 확신도가 기준 이상일 때만 그 선택지, 아니면 기권이다. */
    private String confidentChoiceOrAbstain(Answer answer) {
        double probability = answer.probabilities().get(answer.choice());
        boolean uniqueWinner = answer.probabilities().entrySet().stream()
            .filter(option -> !option.getKey().equals(answer.choice()))
            .allMatch(option -> option.getValue() < probability);
        return uniqueWinner && answer.confidence() >= minConfidence ? answer.choice() : ABSTAIN;
    }

    private static Map<String, Judgement> judgements(Response output, Map<String, Choice> questions) {
        Map<String, Judgement> judgements = new LinkedHashMap<>();
        for (Map.Entry<String, Choice> entry : questions.entrySet()) {
            Answer answer = output.answers().get(entry.getKey());
            if (!validAnswer(answer, entry.getValue())) {
                throw invalid("ANSWER");
            }
            double sum = probabilitySum(answer);
            if (!sumsToOne(sum, ANSWER_PROBABILITY_SUM_TOLERANCE)) {
                throw invalid(String.format(Locale.ROOT, "PROBABILITY_SUM sum=%.4f options=%d",
                    sum, answer.probabilities().size()));
            }
            judgements.put(entry.getKey(), new Judgement(answer.choice(), answer.confidence(), answer.probabilities()));
        }
        return judgements;
    }

    // ---- 기록 -------------------------------------------------------------------------------------------------

    private void recordMetrics(Call call, RuntimeException failure) {
        if (localDiagnostics != null) {
            localDiagnostics.end("jev", call.called, call.startedAt, failure);
        }
        if (metrics != null) {
            String modelVersion = ExternalCallMetrics.modelVersion(call.output == null ? null : call.output.model());
            metrics.record("jev", "analysis", System.nanoTime() - call.startedAt,
                failure != null, ExternalCallMetrics.isTimeout(failure),
                new ExternalCallObserver.Context(call.called, modelVersion));
        }
    }

    /** 200 응답의 기록. 응답이 쓸 수 없어도 공급자가 알려 준 사용량은 남긴다. */
    private static void finishAttempt(String operation, Call call, boolean success) {
        if (call.sent == null || call.sent.response().statusCode() != 200) {
            return;
        }
        Usage usage = call.output == null ? null : call.output.usage();
        ModelCallRecording.Outcome outcome = success
            ? ModelCallRecording.Outcome.SUCCESS
            : ModelCallRecording.Outcome.INVALID_RESPONSE;
        recordAttempt(
            operation,
            call.sent.durationNanos(),
            200,
            outcome,
            usage == null ? null : nonNegative(usage.inputTokens()),
            usage == null ? null : nonNegative(usage.outputTokens()),
            call.output == null ? null : call.output.model()
        );
    }

    private static void recordAttempt(
        String operation,
        long durationNanos,
        Integer status,
        ModelCallRecording.Outcome outcome,
        Long inputTokens,
        Long outputTokens,
        String observedModel
    ) {
        ModelCallRecording.record(new ModelCallRecording.Attempt(
            "jev", operation, durationNanos, status, outcome, inputTokens, outputTokens, observedModel));
    }

    private static Long nonNegative(Long value) {
        return value == null || value < 0 ? null : value;
    }

    // ---- 트레이스 ----------------------------------------------------------------------------------------------

    private <P> Traced<P> beginTrace(
        Supplier<P> projection,
        Function<P, String> stage,
        Function<P, Map<String, Object>> inputs
    ) {
        if (!tracingEnabled || traces == null) {
            return Traced.none();
        }
        try {
            P created = projection.get();
            return new Traced<>(created, traces.begin("jev", stage.apply(created), model, inputs.apply(created)));
        } catch (RuntimeException exception) {
            log.warn("JEV_TRACE_DROPPED reason=input_projection");
            return Traced.none();
        }
    }

    private void completeChooseTrace(
        Traced<JevTraceProjection> traced,
        Response output,
        Map<String, String> selected,
        Integer httpStatus,
        RuntimeException failure
    ) {
        if (traced.trace() == null) {
            return;
        }
        try {
            if (output == null) {
                traces.complete(traced.trace(), Map.of("outcome", "UNAVAILABLE"), Map.of(),
                    failureDiagnostic(failure, httpStatus), httpStatus);
                return;
            }
            JevTraceProjection projection = traced.projection();
            List<Map<String, Object>> answers = new ArrayList<>();
            output.answers().forEach((id, answer) -> answers.add(projection.answer(id, answer.choice(),
                answer.confidence(), answer.probabilities(), selected.get(id),
                projection.conflicts(id, selected.get(id)), minConfidence)));
            traces.complete(traced.trace(), Map.of("answers", List.copyOf(answers), "model", tracedModel(output)),
                Map.of("input_tokens", output.usage().inputTokens(), "output_tokens", output.usage().outputTokens()),
                null, httpStatus);
        } catch (RuntimeException exception) {
            traces.complete(traced.trace(), Map.of("projection", "OUTPUT_UNAVAILABLE"), Map.of(), null, httpStatus);
            log.warn("JEV_TRACE_DROPPED reason=output_projection");
        }
    }

    private void completeAnswerTrace(
        Traced<JevAnswerTraceProjection> traced,
        Response output,
        Map<String, Judgement> judgements,
        Integer httpStatus,
        RuntimeException failure
    ) {
        if (traced.trace() == null) {
            return;
        }
        try {
            Map<String, Number> usage = new LinkedHashMap<>();
            if (output != null && output.usage() != null) {
                Long inputTokens = nonNegative(output.usage().inputTokens());
                Long outputTokens = nonNegative(output.usage().outputTokens());
                if (inputTokens != null) {
                    usage.put("input_tokens", inputTokens);
                }
                if (outputTokens != null) {
                    usage.put("output_tokens", outputTokens);
                }
            }
            if (failure != null) {
                traces.complete(traced.trace(), Map.of("outcome", "UNAVAILABLE"), usage,
                    failureDiagnostic(failure, httpStatus), httpStatus);
                return;
            }
            List<Map<String, Object>> answers = new ArrayList<>();
            judgements.forEach((id, judgement) -> answers.add(traced.projection().answer(id, judgement)));
            traces.complete(traced.trace(), Map.of("answers", List.copyOf(answers), "model", tracedModel(output)),
                usage, null, httpStatus);
        } catch (RuntimeException exception) {
            log.warn("JEV_TRACE_DROPPED reason=output_projection");
        }
    }

    private String tracedModel(Response output) {
        return model.equals(output.model()) ? model : "UNRECOGNIZED_MODEL";
    }

    private static String failureDiagnostic(RuntimeException failure, Integer httpStatus) {
        if (failure instanceof TokenLimitExceeded) {
            return "TOKEN_LIMIT";
        }
        if (ExternalCallMetrics.isTimeout(failure)) {
            return "TIMEOUT";
        }
        if (httpStatus == null) {
            return "CONNECTION_NETWORK";
        }
        return httpStatus != 200 ? "HTTP_ERROR" : "INVALID_RESPONSE_DATA";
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

    private static ResolverException invalid(String reason) {
        log.warn("JEV_INVALID_RESPONSE reason={}", reason);
        return unavailable();
    }

    private static ResolverException unavailable() {
        return new ResolverException("Jev 분석 응답을 사용할 수 없습니다");
    }

    // ---- 타입 -------------------------------------------------------------------------------------------------

    public record Choice(String type, String instructions, Map<String, String> criteria) {
        public Choice(String instructions, Map<String, String> criteria) {
            this("choice", instructions, Map.copyOf(criteria));
        }
    }

    public record Judgement(String choice, double confidence, Map<String, Double> probabilities) {
        public Judgement {
            probabilities = Map.copyOf(probabilities);
        }
    }

    @FunctionalInterface
    interface Sleeper {
        void sleep(Duration delay) throws InterruptedException;
    }

    /** 한 번의 호출 동안 기록에 필요한 값을 모은다. 실패 경로에서도 여기까지 진행된 값으로 기록한다. */
    private static final class Call {
        private final long startedAt = System.nanoTime();
        private boolean called;
        private Integer httpStatus;
        private Sent sent;
        private Response output;
    }

    private record Traced<P>(P projection, LangSmithTraceRecorder.Trace trace) {
        static <P> Traced<P> none() {
            return new Traced<>(null, null);
        }
    }

    private record Sent(HttpResponse<String> response, long durationNanos) {}

    private record Request(Object state, String model, Map<String, Choice> questions) {}

    private record Response(String model, Map<String, Answer> answers, Usage usage) {}

    private record Answer(String type, String choice, Double confidence, Map<String, Double> probabilities) {}

    private record Usage(@JsonProperty("input_tokens") Long inputTokens, @JsonProperty("output_tokens") Long outputTokens) {}
}
