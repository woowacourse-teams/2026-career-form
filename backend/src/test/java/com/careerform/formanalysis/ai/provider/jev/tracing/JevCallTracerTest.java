package com.careerform.formanalysis.ai.provider.jev.tracing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.careerform.ai.jev.JevCallTracing.Trace;
import com.careerform.ai.model.ChoiceModel.Judgement;
import com.careerform.ai.model.ChoiceModel.Question;
import com.careerform.ai.jev.JevExchange.Response;
import com.careerform.formanalysis.ai.analyzer.choice.ChoiceSectionAnalyzer;
import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.common.domain.SectionCategories;
import com.careerform.monitoring.tracing.LangSmithTraceRecorder;

class JevCallTracerTest {

    private static final String SECTION = "section-a";

    @Test
    @DisplayName("답 투영에 실패해도 추적을 닫아 동시 추적 자리를 돌려준다")
    void answerTraceIsCompletedEvenWhenOutputProjectionFails() {
        LangSmithTraceRecorder recorder = recorder();
        JevCallTracer tracer = new JevCallTracer(recorder, true, "jev-test", 0.8);
        Trace trace = tracer.beginAnswer(state(), questions());

        // 선택이 없는 답은 투영 중 예외를 낸다.
        trace.completeAnswer(new Response("jev-test", Map.of(), null), Map.of(SECTION, new Judgement(null, 0.5, Map.of())),
            null, null, 200);

        verify(recorder).complete(any(), eq(Map.of("projection", "OUTPUT_UNAVAILABLE")), eq(Map.of()), isNull(), eq(200));
    }

    @Test
    @DisplayName("추적이 꺼져 있으면 시작하지 않고 빈 추적을 돌려준다")
    void disabledTracingReturnsNoOpTrace() {
        LangSmithTraceRecorder recorder = recorder();
        JevCallTracer tracer = new JevCallTracer(recorder, false, "jev-test", 0.8);

        assertThat(tracer.beginAnswer(state(), questions())).isSameAs(Trace.NONE);
        assertThat(tracer.beginChoose(state(), questions())).isSameAs(Trace.NONE);
        verify(recorder, never()).begin(any(), any(), any(), any());
    }

    private static Map<String, Object> state() {
        Map<String, Object> sections = new LinkedHashMap<>();
        sections.put(SECTION, Map.of("title", "email"));
        return Map.of("sections", sections);
    }

    private static Map<String, Question> questions() {
        Map<String, String> prompts = ChoiceSectionAnalyzer.promptParts(new SectionCategories(new ProfileFields()));
        return Map.of(SECTION, new Question(prompts.get("instructions").replace("{questionId}", SECTION),
            Map.of("PERSONAL", prompts.get("criterion.PERSONAL"), "ABSTAIN", prompts.get("criterion.ABSTAIN"))));
    }

    private static LangSmithTraceRecorder recorder() {
        LangSmithTraceRecorder recorder = mock(LangSmithTraceRecorder.class);
        when(recorder.begin(any(), any(), any(), any())).thenReturn(new LangSmithTraceRecorder.Trace(
            "trace", "jev", "section-classification", "jev-test", null, Instant.EPOCH, 0, Map.of()));
        return recorder;
    }
}
