package com.careerform.formanalysis.generic;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletionException;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import com.careerform.formanalysis.common.domain.SectionCategories;
import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.FieldCandidate;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.FormControl;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.FormElement;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Item;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Section;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Visibility;
import com.careerform.ai.model.ChoiceModel;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest;
import com.careerform.ai.jev.JevChoiceModel;
import com.careerform.ai.jev.JevClient;
import com.careerform.ai.jev.JevTransport;
import com.careerform.formanalysis.ai.provider.jev.tracing.JevClients;

/** 모의 JEV 전송. 공급자 요청 본문을 캡처하고 호출한 스레드에서 응답을 만든다. */
public final class GenericFieldsJevHttp implements JevTransport {

    public static final JsonMapper JSON = JsonMapper.builder().build();
    public static final ProfileFields FIELDS = new ProfileFields();
    public static final SectionCategories CATEGORIES = new SectionCategories(FIELDS);

    public record Call(JsonNode request, Thread thread) {
        List<String> questionIds() {
            List<String> ids = new ArrayList<>();
            request.path("questions").propertyNames().forEach(ids::add);
            return ids;
        }

        public List<String> criteria(String questionId) {
            List<String> keys = new ArrayList<>();
            request.path("questions").path(questionId).path("criteria").propertyNames().forEach(keys::add);
            return keys;
        }

        JsonNode state() {
            return request.path("state");
        }

        String category() {
            return state().path("section").path("category").asString();
        }
    }

    public record Reply(int status, String body) {
    }

    @FunctionalInterface
    public interface Responder {
        Reply reply(Call call) throws Exception;
    }

    private final List<String> bodies = Collections.synchronizedList(new ArrayList<>());
    private final List<Call> calls = Collections.synchronizedList(new ArrayList<>());
    private volatile Responder responder = call -> answerAll(call, null, 0.9);

    /** 가짜 HTTP로 응답하는 JEV를 선택 모델 포트로 감싼다(제품과 같은 JevClient 경로). */
    public static ChoiceModel client(GenericFieldsJevHttp http) {
        return new JevChoiceModel(jevClient(http));
    }

    public static JevClient jevClient(GenericFieldsJevHttp http) {
        JevClient client = JevClients.of("synthetic-test-key", "jev-test", 8000, 0.8, true);
        install(client, http);
        return client;
    }

    public static void install(JevClient client, GenericFieldsJevHttp http) {
        try {
            Field field = JevClient.class.getDeclaredField("transport");
            field.setAccessible(true);
            field.set(client, http);
        }
        catch (ReflectiveOperationException exception) {
            throw new IllegalStateException(exception);
        }
    }

    public void respond(Responder responder) {
        this.responder = responder;
    }

    public List<String> bodies() {
        synchronized (bodies) {
            return List.copyOf(bodies);
        }
    }

    public List<Call> calls() {
        synchronized (calls) {
            return List.copyOf(calls);
        }
    }

    /** 질문마다 choice가 선택지에 있으면 그 키, 없으면 ABSTAIN을 고른 성공 응답. */
    public static Reply answerAll(Call call, String choice, double confidence) {
        Map<String, String> choices = new LinkedHashMap<>();
        call.questionIds().forEach(id -> choices.put(id, choice));
        return answers(call, choices, confidence);
    }

    public static Reply answers(Call call, Map<String, String> choices, double confidence) {
        Map<String, Object> answers = new LinkedHashMap<>();
        for (String id : call.questionIds()) {
            List<String> criteria = call.criteria(id);
            String wanted = choices.get(id);
            String selected = wanted != null && criteria.contains(wanted) ? wanted : JevClient.ABSTAIN;
            Map<String, Double> probabilities = new LinkedHashMap<>();
            criteria.forEach(key -> probabilities.put(key, 0.0));
            probabilities.put(selected, 1.0);
            answers.put(id, Map.of("type", "choice", "choice", selected, "confidence", confidence,
                "probabilities", probabilities));
        }
        return new Reply(200, JSON.writeValueAsString(Map.of("model", "jev-test", "answers", answers,
            "usage", Map.of("input_tokens", 11, "output_tokens", 3))));
    }

    /** src/test/resources/generic의 비식별 요청 fixture를 읽는다. */
    public static GenericFieldsRequest fixture(String name) {
        try (var stream = GenericFieldsJevHttp.class.getResourceAsStream("/generic/" + name)) {
            return JSON.readValue(java.util.Objects.requireNonNull(stream, name), GenericFieldsRequest.class);
        }
        catch (java.io.IOException exception) {
            throw new java.io.UncheckedIOException(exception);
        }
    }

    public static Reply tokenLimit() {
        return new Reply(400, "{\"error_type\":\"max_tokens_exceeded\"}");
    }

    public static FieldCandidate field(String candidateId, String label) {
        return new FieldCandidate(candidateId, FormElement.INPUT, FormControl.TEXT, Visibility.VISIBLE, label,
            null, null, null, null, null, null, null);
    }

    public static Section section(String sectionId, String category, List<FieldCandidate> fields) {
        return new Section(sectionId, null, "학력", fields, null, category);
    }

    public static Section repeatedSection(String sectionId, String category, List<Item> items) {
        return new Section(sectionId, null, "학력", List.of(), items, category);
    }

    public static GenericFieldsRequest request(String host, List<Section> sections) {
        return new GenericFieldsRequest(2, "synthetic-snapshot",
            new GenericFieldsRequest.Site(host, "/apply"), sections);
    }

    @Override
    public JevTransport.Reply send(String body) {
        bodies.add(body);
        Call call = new Call(JSON.readTree(body), Thread.currentThread());
        calls.add(call);
        try {
            Reply reply = responder.reply(call);
            return JevTransport.Reply.of(reply.status(), reply.body());
        }
        catch (Exception exception) {
            throw new CompletionException(exception);
        }
    }
}
