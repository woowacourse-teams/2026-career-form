package com.careerform.ai.openai;

import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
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
import com.careerform.ai.openai.OpenAiChoiceClient.Sleeper;
import com.careerform.ai.openai.OpenAiDecisionResponseReader.Read;
import com.careerform.ai.openai.OpenAiTransport.Reply;
import com.careerform.ai.policy.RetryPolicy;

/**
 * OpenAI Decisions API의 객관식(choice) 클라이언트. 요청 조립과 429 재시도를 맡고 시도마다 {@link ModelCall}에 알린다.
 * 응답 검증은 {@link OpenAiDecisionResponseReader}가 맡는다.
 */
public final class OpenAiDecisionClient {

    public static final String PROVIDER = "openai-decisions";
    public static final URI ENDPOINT = URI.create("https://api.openai.com/v1/decisions");

    private static final Logger log = LoggerFactory.getLogger(OpenAiDecisionClient.class);
    private static final JsonMapper JSON = JsonMapper.builder().build();
    /** 공식 스키마가 정한 질문 하나의 선택지 수 범위. */
    private static final int MIN_CHOICES = 2;
    private static final int MAX_CHOICES = 255;
    /** 결제 한도를 다 썼다는 429 응답의 오류 이름. 속도 한도 429와 달리 기다려도 풀리지 않는다. */
    private static final String QUOTA_ERROR = "insufficient_quota";

    private final OpenAiTransport transport;
    private final String model;
    private final double minConfidence;
    private final RetryPolicy rateLimitRetry;
    private final Sleeper sleeper;
    private final ModelCallObserver observer;

    public OpenAiDecisionClient(
        OpenAiTransport transport,
        String model,
        double minConfidence,
        RetryPolicy rateLimitRetry,
        Sleeper sleeper,
        ModelCallObserver observer
    ) {
        this.transport = transport;
        this.model = model;
        this.minConfidence = minConfidence;
        this.rateLimitRetry = rateLimitRetry;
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
            judgement.confidence() >= minConfidence ? judgement.choice() : ChoiceModel.ABSTAIN));
        return selected;
    }

    /** 요청에 쓰는 모델 이름. */
    public String model() {
        return model;
    }

    private Map<String, Judgement> ask(String operation, Object state, Map<String, Question> questions) {
        if (questions.isEmpty()) {
            return Map.of();
        }
        questions.values().forEach(OpenAiDecisionClient::requireAnswerable);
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
        require(question.criteria().size() >= MIN_CHOICES);
        require(question.criteria().size() <= MAX_CHOICES);
    }

    private static void require(boolean condition) {
        if (!condition) {
            throw unavailable(null);
        }
    }

    private String requestBody(Object state, Map<String, Question> questions) {
        List<ChoiceQuestion> asked = new ArrayList<>();
        questions.forEach((id, question) -> asked.add(ChoiceQuestion.of(id, question)));
        return JSON.writeValueAsString(new Request(model, JSON.writeValueAsString(state), asked));
    }

    /** 200 응답을 받을 때까지 429에만 재시도 정책대로 다시 보낸다. */
    private Reply sendWithRateLimitRetries(ModelCall<Read> call, String body) {
        for (int attempt = 0; ; attempt++) {
            Reply reply = send(call, body);
            if (reply.status() == 200) {
                return reply;
            }
            log.warn("OPENAI_DECISION_UNAVAILABLE status={} attempt={}", reply.status(), attempt + 1);
            Optional<Duration> delay = reply.status() == 429 ? rateLimitRetry.delayBefore(attempt) : Optional.empty();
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
            throw failure(FailureKind.PROVIDER_UNREACHABLE, exception);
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
            Read read = OpenAiDecisionResponseReader.read(reply.body(), questions);
            call.received(read, read.inputTokens(), read.outputTokens(), read.observedModel());
            return read;
        }
        catch (IllegalArgumentException exception) {
            log.warn("OPENAI_DECISION_INVALID_RESPONSE reason={}", exception.getMessage());
            throw exception;
        }
    }

    private void backOff(Duration delay) {
        try {
            sleeper.sleep(delay);
        }
        catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AnalysisFailedException("OpenAI Decisions 응답을 사용할 수 없습니다", exception);
        }
    }

    /** 보낼 수 없는 요청이거나 쓸 수 없는 응답이다. */
    private static ModelCallFailedException unavailable(Throwable cause) {
        return failure(FailureKind.BAD_REQUEST, cause);
    }

    /** 200이 아닌 응답을 공통 분류로 바꾼다. 전송 층이 대기 시간 헤더를 읽지 않아 대기 힌트는 없다. */
    private static ModelCallFailedException rejected(Reply reply) {
        return failure(kindOf(reply), null);
    }

    private static FailureKind kindOf(Reply reply) {
        return switch (reply.status()) {
            case 429 -> reply.body() != null && reply.body().contains(QUOTA_ERROR)
                ? FailureKind.ACCOUNT
                : FailureKind.RATE_LIMITED;
            case 401 -> FailureKind.ACCOUNT;
            default -> reply.status() >= 500 ? FailureKind.PROVIDER_REJECTED : FailureKind.BAD_REQUEST;
        };
    }

    private static ModelCallFailedException failure(FailureKind kind, Throwable cause) {
        return new ModelCallFailedException("OpenAI Decisions 응답을 사용할 수 없습니다", kind, Optional.empty(),
            cause);
    }

    private record Request(String model, String input, List<ChoiceQuestion> questions) {
    }

    /** 선택지는 이름순이다. 불변 Map의 순서는 서버를 켤 때마다 달라 그대로 보내면 같은 질문도 요청이 달라진다. */
    private record ChoiceQuestion(String type, String name, String instructions, List<Choice> choices) {

        private static ChoiceQuestion of(String name, Question question) {
            List<Choice> choices = new ArrayList<>();
            new TreeMap<>(question.criteria()).forEach((value, description) -> choices.add(new Choice(value, description)));
            return new ChoiceQuestion("choice", name, question.instructions(), choices);
        }
    }

    private record Choice(String value, String description) {
    }
}
