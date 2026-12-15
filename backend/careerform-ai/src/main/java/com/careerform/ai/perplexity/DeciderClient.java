package com.careerform.ai.perplexity;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.json.JsonMapper;

import com.careerform.ai.model.AnalysisFailedException;
import com.careerform.ai.model.ChoiceModel;
import com.careerform.ai.model.ChoiceModel.Judgement;
import com.careerform.ai.model.ChoiceModel.Question;
import com.careerform.ai.model.FailureKind;
import com.careerform.ai.model.ModelCallFailedException;
import com.careerform.ai.observation.ModelCall;
import com.careerform.ai.observation.ModelCallObserver;
import com.careerform.ai.observation.ModelCallRecording.Outcome;
import com.careerform.ai.perplexity.DeciderResponseReader.Read;
import com.careerform.ai.perplexity.DeciderTransport.Reply;

/**
 * Perplexity Decisions API의 객관식(choice) 클라이언트. 요청 조립과 429 재시도를 맡고 시도마다 {@link ModelCall}에 알린다.
 * 응답 검증은 {@link DeciderResponseReader}가 맡는다. 입력 한도 초과(400)를 다른 400과 구분하는 값은 공식 문서에 없어
 * 똑같이 실패로 처리한다.
 */
public final class DeciderClient {

    public static final String PROVIDER = "perplexity";

    private static final Logger log = LoggerFactory.getLogger(DeciderClient.class);
    private static final JsonMapper JSON = JsonMapper.builder().build();
    /** 질문 하나의 선택지 수 상한. 공식 스키마의 {@code criteria maxProperties}다. */
    private static final int MAX_OPTIONS_PER_QUESTION = 255;

    private final DeciderTransport transport;
    private final DeciderSettings settings;
    private final Sleeper sleeper;
    private final ModelCallObserver observer;

    public DeciderClient(
        DeciderTransport transport,
        DeciderSettings settings,
        Sleeper sleeper,
        ModelCallObserver observer
    ) {
        validateConfiguration(settings);
        this.transport = transport;
        this.settings = settings;
        this.sleeper = sleeper;
        this.observer = observer;
    }

    /** 질문마다 공급자가 고른 답, 확신도, 선택지별 확률을 그대로 돌려준다. */
    public Map<String, Judgement> answer(Object state, Map<String, Question> questions) {
        return ask("answer", state, questions);
    }

    /** 질문마다 확신도 기준을 넘은 답만 고르고 나머지는 {@link ChoiceModel#ABSTAIN}이다. */
    public Map<String, String> choose(Object state, Map<String, Question> questions) {
        Map<String, String> selected = new LinkedHashMap<>();
        ask("choose", state, questions).forEach((id, judgement) -> selected.put(id,
            judgement.confidence() >= settings.minConfidence() ? judgement.choice() : ChoiceModel.ABSTAIN));
        return selected;
    }

    /** 같은 전송, 설정, 관찰자로 모델 이름만 바꾼 사본. */
    public DeciderClient withModel(String nextModel) {
        return new DeciderClient(transport, settings.withModel(nextModel), sleeper, observer);
    }

    /** 요청에 쓰는 모델 이름. */
    public String model() {
        return settings.model();
    }

    private Map<String, Judgement> ask(String operation, Object state, Map<String, Question> questions) {
        if (questions.isEmpty()) {
            return Map.of();
        }
        questions.values().forEach(DeciderClient::requireAnswerable);
        String body = requestBody(state, questions);
        ModelCall<Read> call = ModelCall.start(observer, PROVIDER, operation, "analysis");
        try {
            call.sending(operation);
            Read read = readReply(call, sendWithRateLimitRetries(call, body), questions);
            call.succeed(() -> { });
            return read.judgements();
        }
        catch (AnalysisFailedException failure) {
            call.fail(failure, () -> { });
            throw failure;
        }
        catch (RuntimeException exception) {
            AnalysisFailedException failure = unavailable(exception);
            call.fail(failure, () -> { });
            throw failure;
        }
    }

    private static void requireAnswerable(Question question) {
        require(question.criteria().containsKey(ChoiceModel.ABSTAIN));
        require(question.criteria().size() <= MAX_OPTIONS_PER_QUESTION);
    }

    private static void require(boolean condition) {
        if (!condition) {
            throw unavailable(null);
        }
    }

    private String requestBody(Object state, Map<String, Question> questions) {
        Map<String, ChoiceQuestion> asked = new LinkedHashMap<>();
        questions.forEach((id, question) -> asked.put(id, ChoiceQuestion.from(question)));
        return JSON.writeValueAsString(new Request(settings.model(), state, asked));
    }

    /** 200 응답을 받을 때까지 429에만 재시도 정책대로 다시 보낸다. */
    private Reply sendWithRateLimitRetries(ModelCall<Read> call, String body) {
        for (int attempt = 0; ; attempt++) {
            Reply reply = send(call, body);
            if (reply.status() == 200) {
                return reply;
            }
            log.warn("DECIDER_UNAVAILABLE status={} attempt={}", reply.status(), attempt + 1);
            Optional<Duration> delay = reply.status() == 429
                ? settings.rateLimitRetry().delayBefore(attempt, reply.retryAfter())
                : Optional.empty();
            backOff(delay.orElseThrow(() -> rejected(reply)));
        }
    }

    /** HTTP 시도 하나를 보내고 걸린 시간과 결과를 {@link ModelCall}에 알린다. */
    private Reply send(ModelCall<Read> call, String body) {
        long started = System.nanoTime();
        Reply reply;
        try {
            reply = transport.send(body);
        }
        catch (RuntimeException exception) {
            call.failedToSend(System.nanoTime() - started, exception);
            throw failure(FailureKind.PROVIDER_UNREACHABLE, Optional.empty(), exception);
        }
        long duration = System.nanoTime() - started;
        if (reply.status() == 200) {
            call.responded(duration);
        }
        else {
            call.rejected(duration, reply.status(), Outcome.HTTP_ERROR);
        }
        return reply;
    }

    private static Read readReply(ModelCall<Read> call, Reply reply, Map<String, Question> questions) {
        try {
            Read read = DeciderResponseReader.read(reply.body(), questions);
            call.received(read, read.inputTokens(), read.outputTokens(), read.observedModel());
            return read;
        }
        catch (IllegalArgumentException exception) {
            log.warn("DECIDER_INVALID_RESPONSE reason={}", exception.getMessage());
            throw exception;
        }
    }

    private void backOff(Duration delay) {
        try {
            sleeper.sleep(delay);
        }
        catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AnalysisFailedException("Perplexity 선택 응답을 사용할 수 없습니다", exception);
        }
    }

    private static void validateConfiguration(DeciderSettings settings) {
        boolean valid = settings.model() != null && !settings.model().isBlank()
            && settings.minConfidence() >= 0 && settings.minConfidence() <= 1
            && settings.rateLimitRetry() != null;
        if (!valid) {
            throw new IllegalStateException("Invalid Perplexity configuration");
        }
    }

    /** 보낼 수 없는 요청이거나 쓸 수 없는 응답이다. */
    private static ModelCallFailedException unavailable(Throwable cause) {
        return failure(FailureKind.BAD_REQUEST, Optional.empty(), cause);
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

    private static ModelCallFailedException failure(
        FailureKind kind,
        Optional<Duration> retryAfter,
        Throwable cause
    ) {
        return new ModelCallFailedException("Perplexity 선택 응답을 사용할 수 없습니다", kind, retryAfter, cause);
    }

    private record Request(String model, Object state, Map<String, ChoiceQuestion> questions) {
    }

    /** 선택지는 이름순이다. 불변 Map의 순서는 서버를 켤 때마다 달라 그대로 보내면 같은 질문도 요청이 달라진다. */
    private record ChoiceQuestion(String type, String instructions, Map<String, String> criteria) {

        private static ChoiceQuestion from(Question question) {
            return new ChoiceQuestion("choice", question.instructions(), new TreeMap<>(question.criteria()));
        }
    }

    @FunctionalInterface
    public interface Sleeper {
        void sleep(Duration delay) throws InterruptedException;
    }
}
