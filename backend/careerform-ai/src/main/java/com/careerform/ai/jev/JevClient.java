package com.careerform.ai.jev;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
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
import com.careerform.ai.jev.JevExchange.Request;
import com.careerform.ai.jev.JevExchange.Response;
import com.careerform.ai.jev.JevExchange.Usage;
import com.careerform.ai.jev.JevTransport.Reply;
import com.careerform.ai.model.AnalysisFailedException;
import com.careerform.ai.model.ChoiceModel.Judgement;
import com.careerform.ai.model.ChoiceModel.Question;
import com.careerform.ai.model.FailureKind;
import com.careerform.ai.model.ModelCallFailedException;
import com.careerform.ai.model.TokenLimitExceededException;
import com.careerform.ai.observation.ModelCall;
import com.careerform.ai.observation.ModelCallObserver;
import com.careerform.ai.observation.ModelCallRecording.Outcome;
import com.careerform.ai.observation.Timeouts;
import com.careerform.ai.policy.RetryPolicy;

/**
 * JEV typed-question API 클라이언트. 요청 조립, 응답 검증, 429 재시도, 토큰 한도 판별을 맡고 전송은 {@link JevTransport}가 맡는다.
 * 지표와 추적은 {@link ModelCallObserver}와 {@link JevCallTracing}으로 앱에 넘긴다.
 */
public final class JevClient {
    public static final String PROVIDER = "jev";
    public static final String ABSTAIN = "ABSTAIN";

    private static final Logger log = LoggerFactory.getLogger(JevClient.class);

    // 공급자가 공식으로 정한 규칙만 상수로 둔다. 나머지 한도와 재시도 방식은 JevSettings로 받는다.
    /** Choice 질문 하나의 보기 수 상한. 공식 스키마의 {@code criteria maxProperties}다. */
    private static final int MAX_OPTIONS_PER_QUESTION = 255;
    /** 요청 본문 상한 32 MiB. 넘으면 공급자가 413으로 거절한다. */
    private static final int MAX_REQUEST_BYTES = 32 * 1024 * 1024;
    /** 입력이 모델 문맥 길이를 넘었다는 400 응답의 오류 이름. 공식 문서에는 400 설명에 괄호로만 나온다. */
    private static final String TOKEN_LIMIT_ERROR = "max_tokens_exceeded";
    /** 오류 응답에서 오류 이름만 읽는다. {@code error_type} 필드는 공식 문서에 없고 실제 응답 모양을 따른다. */
    private static final Pattern ERROR_TYPE = Pattern.compile("\"error_type\"\\s*:\\s*\"([a-z_]{1,64})\"");

    private final String model;
    private final boolean dataPolicyReviewed;
    private final RetryPolicy rateLimitRetry;
    private final Integer maxResponseChars;
    private final JevResponseReader reader;
    private final ModelCallObserver observer;
    private final JevTransport transport;
    private final JevCallTracing tracing;
    private final JsonMapper mapper = strictMapper();
    private final Sleeper sleeper = Thread::sleep;

    public JevClient(
        JevTransport transport,
        JevSettings settings,
        ModelCallObserver observer,
        JevCallTracing tracing
    ) {
        validateConfiguration(settings);
        this.transport = transport;
        this.model = settings.model();
        this.dataPolicyReviewed = settings.dataPolicyReviewed();
        this.rateLimitRetry = settings.rateLimitRetry();
        this.maxResponseChars = settings.maxResponseChars();
        this.reader = new JevResponseReader(settings.minConfidence());
        this.observer = observer == null ? ModelCallObserver.NONE : observer;
        this.tracing = tracing == null ? JevCallTracing.NONE : tracing;
    }

    /**
     * 객관식 답을 그대로 받는다. 공급자의 choice·confidence·probabilities를 min-confidence 컷 없이 그대로 반환한다.
     * 확률 합 허용 오차 0.05, 429 지수 백오프 재시도, 토큰 한도 예외는 이 경로에만 적용한다.
     */
    public Map<String, Judgement> answer(Object state, Map<String, Question> questions) {
        if (questions.isEmpty()) {
            return Map.of();
        }
        requireAnswerable(questions);
        Trace trace = tracing.beginAnswer(state, questions);
        ModelCall<Response> call = ModelCall.start(observer, PROVIDER, "answer", "analysis");
        try {
            Response output = exchange(call, state, questions, true);
            if (!reader.validEnvelope(output, questions)) {
                throw JevResponseReader.invalid("ENVELOPE");
            }
            Map<String, Judgement> judgements = reader.judgements(output, questions);
            call.succeed(() -> trace.completeAnswer(output, judgements, null, null, call.httpStatus()));
            return Map.copyOf(judgements);
        } catch (TokenLimitExceededException | AnalysisFailedException exception) {
            failAnswer(call, trace, exception);
            throw exception;
        } catch (RuntimeException exception) {
            failAnswer(call, trace, exception);
            throw unclassifiable(exception);
        }
    }

    private void failAnswer(ModelCall<Response> call, Trace trace, RuntimeException exception) {
        call.fail(exception, () -> trace.completeAnswer(call.output(), Map.of(), exception,
            failureDiagnostic(exception, call.httpStatus()), call.httpStatus()));
    }

    /** 질문마다 확신할 수 있는 선택지 하나를 고른다. 확신하지 못한 질문은 {@link #ABSTAIN}이다. */
    public Map<String, String> choose(Object state, Map<String, Question> questions) {
        if (questions.isEmpty()) {
            return Map.of();
        }
        requireAnswerable(questions);
        Trace trace = tracing.beginChoose(state, questions);
        ModelCall<Response> call = ModelCall.start(observer, PROVIDER, "choose", "analysis");
        try {
            Response output = exchange(call, state, questions, false);
            Map<String, String> selected = reader.select(output, questions);
            call.succeed(() -> trace.completeChoose(output, selected, null, null, call.httpStatus()));
            return Map.copyOf(selected);
        } catch (AnalysisFailedException exception) {
            failChoose(call, trace, exception);
            throw exception;
        } catch (RuntimeException exception) {
            failChoose(call, trace, exception);
            throw unclassifiable(exception);
        }
    }

    private void failChoose(ModelCall<Response> call, Trace trace, RuntimeException exception) {
        call.fail(exception, () -> trace.completeChoose(null, Map.of(), exception,
            failureDiagnostic(exception, call.httpStatus()), call.httpStatus()));
    }

    /** 요청에 쓰는 모델 이름. */
    public String model() {
        return model;
    }

    // ---- 요청 -------------------------------------------------------------------------------------------------

    /** 데이터 정책 검토 전이거나, 보기가 공급자 상한을 넘거나, 기권 선택지가 없는 질문이 있으면 보내지 않는다. */
    private void requireAnswerable(Map<String, Question> questions) {
        if (!dataPolicyReviewed
            || questions.values().stream().anyMatch(JevClient::unanswerable)) {
            throw unavailable();
        }
    }

    private static boolean unanswerable(Question question) {
        return question.criteria().size() > MAX_OPTIONS_PER_QUESTION || !question.criteria().containsKey(ABSTAIN);
    }

    private String requestBody(Object state, Map<String, Question> questions) {
        String json = mapper.writeValueAsString(Request.of(state, model, questions));
        if (json.getBytes(StandardCharsets.UTF_8).length > MAX_REQUEST_BYTES) {
            throw unavailable();
        }
        return json;
    }

    // ---- 전송 -------------------------------------------------------------------------------------------------

    /**
     * 요청을 보내고 200 응답을 해석한다. {@code retryRateLimit}이면 429에 재시도 정책대로 다시 보낸다.
     * {@code choose}는 응답 모양이 맞지 않으면 여기서 실패한다. {@code answer}는 모양 검사를 호출한 쪽이 한다.
     */
    private Response exchange(
        ModelCall<Response> call,
        Object state,
        Map<String, Question> questions,
        boolean retryRateLimit
    ) {
        String body = requestBody(state, questions);
        call.sending(state.getClass().getSimpleName());
        Reply reply = retryRateLimit
            ? sendWithRateLimitRetries(body, call)
            : send(body, call);
        if (reply.status() != 200) {
            throw rejected(reply);
        }
        if (tooLarge(reply)) {
            throw unavailable();
        }
        Response output = mapper.readValue(reply.body(), Response.class);
        Usage usage = output.usage();
        call.received(output, usage == null ? null : usage.knownInputTokens(),
            usage == null ? null : usage.knownOutputTokens(), output.model());
        if (!retryRateLimit && !reader.validEnvelope(output, questions)) {
            throw unavailable();
        }
        return output;
    }

    /** 429에만 재시도 정책대로 다시 보낸다. 입력 토큰 초과(400)는 {@link TokenLimitExceededException}로 알린다. */
    private Reply sendWithRateLimitRetries(String body, ModelCall<Response> call) {
        for (int attempt = 0; ; attempt++) {
            Reply reply = send(body, call);
            if (reply.status() == 200) {
                return reply;
            }
            String errorType = errorType(reply.body());
            log.warn("JEV_UNAVAILABLE status={} errorType={} attempt={}", reply.status(), errorType, attempt + 1);
            if (reply.status() == 400 && TOKEN_LIMIT_ERROR.equals(errorType)) {
                throw new TokenLimitExceededException();
            }
            Optional<Duration> delay = reply.status() == 429
                ? rateLimitRetry.delayBefore(attempt, reply.retryAfter())
                : Optional.empty();
            if (delay.isEmpty()) {
                throw rejected(reply);
            }
            backOff(delay.get());
        }
    }

    private void backOff(Duration delay) {
        try {
            sleeper.sleep(delay);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AnalysisFailedException("Jev 분석 응답을 사용할 수 없습니다", exception);
        }
    }

    /** HTTP 시도 하나를 보내고 전송 직전부터 전체 응답 수신까지의 시간을 {@link ModelCall}에 알린다. */
    private Reply send(String body, ModelCall<Response> call) {
        long started = System.nanoTime();
        Reply reply;
        try {
            reply = transport.send(body);
        } catch (RuntimeException exception) {
            call.failedToSend(System.nanoTime() - started, exception);
            throw failure(FailureKind.PROVIDER_UNREACHABLE, Optional.empty(), exception);
        }
        long duration = System.nanoTime() - started;
        if (reply.status() == 200) {
            call.responded(duration);
        } else {
            call.rejected(duration, reply.status(), isTokenLimit(reply) ? Outcome.TOKEN_LIMIT : Outcome.HTTP_ERROR);
        }
        return reply;
    }

    private static boolean isTokenLimit(Reply reply) {
        return reply.status() == 400 && TOKEN_LIMIT_ERROR.equals(errorType(reply.body()));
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
    private boolean tooLarge(Reply reply) {
        return maxResponseChars != null && reply.body().length() > maxResponseChars;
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

    /** 보낼 수 없는 요청이거나 쓸 수 없는 응답이다. */
    public static ModelCallFailedException unavailable() {
        return failure(FailureKind.BAD_REQUEST, Optional.empty(), null);
    }

    /** 200이 아닌 응답을 공통 분류로 바꾼다. 공급자가 알려 준 대기 시간을 함께 담는다. */
    private static ModelCallFailedException rejected(Reply reply) {
        return failure(kindOf(reply.status()), reply.retryAfter(), null);
    }

    private static FailureKind kindOf(int status) {
        return switch (status) {
            case 429 -> FailureKind.RATE_LIMITED;
            case 401 -> FailureKind.ACCOUNT;
            default -> status >= 500 ? FailureKind.PROVIDER_REJECTED : FailureKind.BAD_REQUEST;
        };
    }

    /** 응답 해석처럼 분류 없이 난 예외는 요청 오류로 올린다. */
    private static ModelCallFailedException unclassifiable(RuntimeException exception) {
        return failure(FailureKind.BAD_REQUEST, Optional.empty(), exception);
    }

    private static ModelCallFailedException failure(
        FailureKind kind,
        Optional<Duration> retryAfter,
        Throwable cause
    ) {
        return new ModelCallFailedException("Jev 분석 응답을 사용할 수 없습니다", kind, retryAfter, cause);
    }

    // ---- 타입 -------------------------------------------------------------------------------------------------

    @FunctionalInterface
    public interface Sleeper {
        void sleep(Duration delay) throws InterruptedException;
    }

}
