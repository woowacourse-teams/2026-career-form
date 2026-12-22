package com.careerform.ai.policy;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.careerform.ai.model.TokenLimitExceededException;

class TokenLimitSplitterTest {

    private final TokenLimitSplitter splitter = new TokenLimitSplitter("TEST");

    @Test
    @DisplayName("한도 안이면 묶음 그대로 한 번 묻는다")
    void asksOnceWithinLimit() {
        List<List<String>> calls = new ArrayList<>();
        Map<String, String> answers = new HashMap<>();

        splitter.ask(List.of("a", "b", "c"), recording(calls, 3), question -> Map.of(), answers);

        assertThat(calls).containsExactly(List.of("a", "b", "c"));
        assertThat(answers).containsOnlyKeys("a", "b", "c");
    }

    @Test
    @DisplayName("한도를 넘으면 앞쪽이 큰 반으로 나눠 차례로 묻는다")
    void splitsIntoHalvesFrontLoaded() {
        List<List<String>> calls = new ArrayList<>();
        Map<String, String> answers = new LinkedHashMap<>();

        splitter.ask(List.of("a", "b", "c", "d", "e"), recording(calls, 2), question -> Map.of(), answers);

        assertThat(calls).containsExactly(
            List.of("a", "b", "c", "d", "e"),
            List.of("a", "b", "c"),
            List.of("a", "b"),
            List.of("c"),
            List.of("d", "e"));
        assertThat(answers).containsOnlyKeys("a", "b", "c", "d", "e");
    }

    @Test
    @DisplayName("질문 하나로도 넘으면 그 질문만 마지막 수단에 맡기고, 다른 묶음의 답은 남긴다")
    void singleQuestionGoesToLastResortAndKeepsSiblings() {
        List<List<String>> calls = new ArrayList<>();
        List<String> lastResort = new ArrayList<>();
        Map<String, String> answers = new HashMap<>();
        Function<List<String>, Map<String, String>> call = batch -> {
            calls.add(List.copyOf(batch));
            if (batch.contains("big")) {
                throw new TokenLimitExceededException();
            }
            Map<String, String> result = new HashMap<>();
            batch.forEach(question -> result.put(question, "answer"));
            return result;
        };

        splitter.ask(List.of("big", "small"), call, question -> {
            lastResort.add(question);
            return question.equals("big") ? Map.of() : Map.of(question, "reduced");
        }, answers);

        assertThat(lastResort).containsExactly("big");
        assertThat(answers).containsOnly(Map.entry("small", "answer"));
    }

    private static Function<List<String>, Map<String, String>> recording(List<List<String>> calls, int limit) {
        return batch -> {
            calls.add(List.copyOf(batch));
            if (batch.size() > limit) {
                throw new TokenLimitExceededException();
            }
            Map<String, String> result = new HashMap<>();
            batch.forEach(question -> result.put(question, "answer"));
            return result;
        };
    }
}
