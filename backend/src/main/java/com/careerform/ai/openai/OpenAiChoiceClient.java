package com.careerform.ai.openai;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import com.careerform.ai.model.AnalysisFailedException;
import com.careerform.ai.model.ChoiceModel;
import com.careerform.ai.model.ChoiceModel.Judgement;
import com.careerform.ai.model.ChoiceModel.Question;
import com.careerform.ai.model.TokenLimitExceededException;
import com.careerform.ai.observation.ModelCall;
import com.careerform.ai.observation.ModelCallObserver;
import com.careerform.ai.observation.ModelCallRecording.Outcome;
import com.careerform.ai.openai.OpenAiChoiceResponseReader.Read;
import com.careerform.ai.openai.OpenAiChoiceSettings.ResponseFormat;
import com.careerform.ai.openai.OpenAiTransport.Reply;

/**
 * OpenAI Chat Completions(또는 같은 형식의 호환 서버) 객관식 클라이언트. 요청 조립, 429 재시도(설정의 {@code RetryPolicy}), 입력 토큰 한도
 * 판별을 맡고, HTTP 시도마다 응답시간·상태·토큰을 공급자 이름으로 {@link ModelCall}에 알린다.
 * 스키마는 {@link OpenAiChoiceSchema}가, 응답 검증은 {@link OpenAiChoiceResponseReader}가 맡는다.
 */
public final class OpenAiChoiceClient {

    /** 엄격 스키마가 없는 json_object 형식에서 답 모양을 알리는 문구. 시스템 프롬프트 뒤에 붙는다. */
    static final String JSON_OBJECT_SUFFIX = " Return only a JSON object whose keys are exactly the question ids, "
        + "each mapped to an object {\"choice\": <one criteria key>, \"confidence\": <number between 0 and 1>}.";
    private static final Pattern ERROR_CODE = Pattern.compile("\"code\"\\s*:\\s*\"([a-z_]{1,64})\"");
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Logger log = LoggerFactory.getLogger(OpenAiChoiceClient.class);

    private final OpenAiTransport transport;
    private final OpenAiChoiceSettings settings;
    private final Sleeper sleeper;
    private final ModelCallObserver observer;

    /** 호출 시작·끝을 지표로 넘기지 않는다. */
    public OpenAiChoiceClient(OpenAiTransport transport, OpenAiChoiceSettings settings, Sleeper sleeper) {
        this(transport, settings, sleeper, ModelCallObserver.NONE);
    }

    /** 호출마다 시작·끝을 {@code observer}에 공급자 이름과 {@code analysis}로 알린다. */
    public OpenAiChoiceClient(
        OpenAiTransport transport,
        OpenAiChoiceSettings settings,
        Sleeper sleeper,
        ModelCallObserver observer
    ) {
        validateConfiguration(settings);
        this.transport = transport;
        this.settings = settings;
        this.sleeper = sleeper;
        this.observer = observer == null ? ModelCallObserver.NONE : observer;
    }

    /** 같은 전송·설정·관찰자로 모델 이름만 바꾼 사본. */
    public OpenAiChoiceClient withModel(String nextModel) {
        return new OpenAiChoiceClient(transport, settings.withModel(nextModel), sleeper, observer);
    }

    public OpenAiChoiceSettings settings() {
        return settings;
    }

    /** 실제로 보내는 시스템 메시지. json_object 형식이면 답 모양 안내를 덧붙인다. */
    public String systemMessage() {
        return settings.protocol().format() == ResponseFormat.JSON_OBJECT
            ? settings.systemPrompt() + JSON_OBJECT_SUFFIX
            : settings.systemPrompt();
    }

    /** 질문마다 공급자가 고른 답과 확신도를 그대로 돌려준다. */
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

    private Map<String, Judgement> ask(String operation, Object state, Map<String, Question> questions) {
        if (questions.isEmpty()) {
            return Map.of();
        }
        if (questions.values().stream().anyMatch(question -> !question.criteria().containsKey(ChoiceModel.ABSTAIN))) {
            throw unavailable();
        }
        String body = requestBody(state, questions);
        ModelCall<Map<String, Judgement>> call =
            ModelCall.start(observer, settings.protocol().provider(), operation, "analysis");
        try {
            call.sending(operation);
            Map<String, Judgement> judgements = exchange(call, body, questions);
            call.succeed(() -> { });
            return judgements;
        }
        catch (RuntimeException exception) {
            call.fail(exception, () -> { });
            throw exception;
        }
    }

    /** 429에만 재시도 정책대로 다시 보내고, 200 응답을 검증해 답을 꺼낸다. 시도마다 {@link ModelCall}에 알린다. */
    private Map<String, Judgement> exchange(
        ModelCall<Map<String, Judgement>> call,
        String body,
        Map<String, Question> questions
    ) {
        for (int attempt = 0; ; attempt++) {
            long started = System.nanoTime();
            Reply reply;
            try {
                reply = transport.send(body);
            }
            catch (RuntimeException exception) {
                call.failedToSend(System.nanoTime() - started, exception);
                throw unavailable();
            }
            long duration = System.nanoTime() - started;
            if (reply.status() == 200) {
                call.responded(duration);
                Read read = OpenAiChoiceResponseReader.read(reply.body(), questions, settings.maxResponseChars());
                call.received(read.judgements(), read.inputTokens(), read.outputTokens(), read.observedModel());
                if (read.rejection() != null) {
                    log.warn("OPENAI_CHOICE_INVALID_RESPONSE reason={}", read.rejection());
                    throw unavailable();
                }
                return read.judgements();
            }
            String code = errorCode(reply.body());
            boolean tokenLimit = reply.status() == 400 && "context_length_exceeded".equals(code);
            call.rejected(duration, reply.status(), tokenLimit ? Outcome.TOKEN_LIMIT : Outcome.HTTP_ERROR);
            log.warn("OPENAI_CHOICE_UNAVAILABLE status={} code={} attempt={}", reply.status(), code, attempt + 1);
            if (tokenLimit) {
                throw new TokenLimitExceededException();
            }
            Optional<Duration> delay = reply.status() == 429
                ? settings.rateLimitRetry().delayBefore(attempt)
                : Optional.empty();
            if (delay.isEmpty()) {
                throw unavailable();
            }
            backoff(delay.get());
        }
    }

    private String requestBody(Object state, Map<String, Question> questions) {
        ObjectNode user = JSON.createObjectNode();
        user.set("state", JSON.valueToTree(state));
        ObjectNode asked = user.putObject("questions");
        questions.forEach((id, question) -> {
            ObjectNode node = asked.putObject(id);
            node.put("instructions", question.instructions());
            ObjectNode criteria = node.putObject("criteria");
            new TreeMap<>(question.criteria()).forEach(criteria::put);
        });
        ObjectNode root = JSON.createObjectNode();
        root.put("model", settings.model());
        if (settings.protocol().reasoningEffort() != null) {
            root.put("reasoning_effort", settings.protocol().reasoningEffort());
        }
        root.put("store", false);
        ArrayNode messages = root.putArray("messages");
        messages.addObject().put("role", "system").put("content", systemMessage());
        messages.addObject().put("role", "user").put("content", user.toString());
        ObjectNode format = root.putObject("response_format");
        if (settings.protocol().format() == ResponseFormat.JSON_OBJECT) {
            format.put("type", "json_object");
            return root.toString();
        }
        format.put("type", "json_schema");
        ObjectNode jsonSchema = format.putObject("json_schema");
        jsonSchema.put("name", "choice_answers");
        jsonSchema.put("strict", true);
        jsonSchema.set("schema", OpenAiChoiceSchema.of(questions));
        return root.toString();
    }

    private void backoff(Duration delay) {
        try {
            sleeper.sleep(delay);
        }
        catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw unavailable();
        }
    }

    /** 응답 본문은 기록하지 않고 닫힌 문자 집합의 오류 코드만 진단에 쓴다. */
    private static String errorCode(String body) {
        if (body == null) {
            return "NONE";
        }
        Matcher matcher = ERROR_CODE.matcher(body.length() > 4096 ? body.substring(0, 4096) : body);
        return matcher.find() ? matcher.group(1) : "UNRECOGNIZED";
    }

    private static void validateConfiguration(OpenAiChoiceSettings settings) {
        boolean valid = settings != null
            && settings.systemPrompt() != null && !settings.systemPrompt().isBlank()
            && settings.protocol() != null
            && settings.model() != null && !settings.model().isBlank()
            && settings.minConfidence() >= 0 && settings.minConfidence() <= 1
            && settings.rateLimitRetry() != null
            && (settings.maxResponseChars() == null || settings.maxResponseChars() >= 1);
        if (!valid) {
            throw new IllegalStateException("Invalid OpenAI choice model configuration");
        }
    }

    private static AnalysisFailedException unavailable() {
        return new AnalysisFailedException("OpenAI 선택 응답을 사용할 수 없습니다");
    }

    @FunctionalInterface
    public interface Sleeper {
        void sleep(Duration delay) throws InterruptedException;
    }
}
