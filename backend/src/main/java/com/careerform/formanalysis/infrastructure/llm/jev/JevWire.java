package com.careerform.formanalysis.infrastructure.llm.jev;

import java.net.http.HttpResponse;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonProperty;

import com.careerform.formanalysis.infrastructure.llm.jev.JevClient.Choice;

/** JEV와 주고받는 JSON 모양과 한 번의 호출 동안 모으는 값. */
final class JevWire {

    private JevWire() {
    }

    /** 한 번의 호출 동안 기록에 필요한 값을 모은다. 실패 경로에서도 여기까지 진행된 값으로 기록한다. */
    static final class Call {
        final long startedAt = System.nanoTime();
        boolean called;
        Integer httpStatus;
        Sent sent;
        Response output;
    }

    record Sent(HttpResponse<String> response, long durationNanos) {}

    record Request(Object state, String model, Map<String, Choice> questions) {}

    record Response(String model, Map<String, Answer> answers, Usage usage) {}

    record Answer(String type, String choice, Double confidence, Map<String, Double> probabilities) {}

    record Usage(@JsonProperty("input_tokens") Long inputTokens, @JsonProperty("output_tokens") Long outputTokens) {}
}
