package com.careerform.ai.jev;

import java.util.Map;

import com.fasterxml.jackson.annotation.JsonProperty;

import com.careerform.ai.jev.JevClient.Choice;

/** JEV와 주고받는 JSON 모양. */
public final class JevExchange {

    private JevExchange() {
    }

    public record Request(Object state, String model, Map<String, Choice> questions) {}

    public record Response(String model, Map<String, Answer> answers, Usage usage) {}

    public record Answer(String type, String choice, Double confidence, Map<String, Double> probabilities) {}

    public record Usage(@JsonProperty("input_tokens") Long inputTokens, @JsonProperty("output_tokens") Long outputTokens) {

        /** 음수는 모르는 값으로 본다. */
        public Long knownInputTokens() {
            return known(inputTokens);
        }

        /** 음수는 모르는 값으로 본다. */
        public Long knownOutputTokens() {
            return known(outputTokens);
        }

        private static Long known(Long value) {
            return value == null || value < 0 ? null : value;
        }
    }
}
