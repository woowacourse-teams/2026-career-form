package com.careerform.formanalysis.ai.analyzer.choice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.careerform.ai.model.AnalysisFailedException;
import com.careerform.ai.model.ChoiceModel;
import com.careerform.ai.model.ChoiceModel.Judgement;
import com.careerform.ai.model.TokenLimitExceededException;
import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.common.domain.SectionCategories;
import com.careerform.formanalysis.generic.section.api.dto.request.SectionClassificationRequest.ControlKind;
import com.careerform.formanalysis.generic.section.application.port.SectionAnalyzer.Classification;
import com.careerform.formanalysis.generic.section.application.port.SectionAnalyzer.SectionShape;

@DisplayName("선택 모델 섹션 분류기")
class ChoiceSectionAnalyzerTest {

    private static final SectionCategories CATEGORIES = new SectionCategories(new ProfileFields());

    @Test
    @DisplayName("섹션 60개가 토큰 한도를 넘으면 반으로 나눠 다시 묻고 60개 분류를 모두 돌려준다")
    void splitsSectionsInHalfWhenTokenLimitIsExceeded() {
        RecordingModel model = new RecordingModel(30, Set.of());

        Map<String, Classification> results = analyzer(model).classify(sections(60));

        assertThat(results).hasSize(60);
        assertThat(model.calls).extracting(call -> call.questionIds().size()).containsExactly(60, 30, 30);
    }

    @Test
    @DisplayName("한도 안의 섹션은 한 번만 묻고 모델 답을 그대로 분류로 돌려준다")
    void asksOnceWithinTokenLimit() {
        RecordingModel model = new RecordingModel(30, Set.of());

        Map<String, Classification> results = analyzer(model).classify(sections(5));

        assertThat(model.calls).hasSize(1);
        assertThat(results).hasSize(5);
        IntStream.range(0, 5).forEach(index -> assertThat(results.get("s" + index))
            .isEqualTo(new Classification(RecordingModel.CHOICE, RecordingModel.confidence("section_" + index))));
    }

    @Test
    @DisplayName("질문 하나로도 한도를 넘는 섹션만 답 없이 두고 나머지 섹션 분류는 남긴다")
    void leavesOnlyTheOversizedSectionUnanswered() {
        RecordingModel model = new RecordingModel(30, Set.of("section_7"));

        Map<String, Classification> results = analyzer(model).classify(sections(10));

        assertThat(results).doesNotContainKey("s7").hasSize(9);
        IntStream.range(0, 10).filter(index -> index != 7)
            .forEach(index -> assertThat(results).containsKey("s" + index));
    }

    @Test
    @DisplayName("나눈 호출도 전체 섹션 state와 처음 정한 질문 id를 쓰므로 부모 참조가 유지된다")
    void splitCallsKeepFullStateAndOriginalQuestionIds() {
        RecordingModel model = new RecordingModel(2, Set.of());
        List<SectionShape> sections = List.of(
            section("parent", null), section("child", "parent"), section("other", null), section("last", null));

        analyzer(model).classify(sections);

        assertThat(model.calls).hasSize(3);
        assertThat(model.calls).extracting(Call::questionIds).containsExactly(
            List.of("section_0", "section_1", "section_2", "section_3"),
            List.of("section_0", "section_1"),
            List.of("section_2", "section_3"));
        assertThat(model.calls).allSatisfy(call -> {
            assertThat(call.sections()).containsOnlyKeys("section_0", "section_1", "section_2", "section_3");
            assertThat(call.sections().get("section_1")).containsEntry("parent", "section_0");
        });
    }

    /** 시한이 걸린 일은 시한마다 새 스레드에서 돈다. 모든 호출의 스레드가 같으면 시한 하나로 묶인 것이다. */
    @Test
    @DisplayName("나눠 묻는 도중 시한을 넘기면 분석 실패로 돌리고, 나눈 호출마다 시한을 새로 주지 않는다")
    void failsWhenOneBudgetForTheWholeSplitRunsOut() throws Exception {
        CountDownLatch secondHalfAsked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        List<Thread> callThreads = new CopyOnWriteArrayList<>();
        RecordingModel model = new RecordingModel(2, Set.of()) {
            @Override
            public Answers answer(Object state, Map<String, Question> questions) {
                callThreads.add(Thread.currentThread());
                if (List.copyOf(questions.keySet()).equals(List.of("section_2", "section_3"))) {
                    secondHalfAsked.countDown();
                    awaitQuietly(release);
                }
                return super.answer(state, questions);
            }
        };

        try {
            assertThatThrownBy(() -> new ChoiceSectionAnalyzer(model, CATEGORIES, TimeBudget.of(Duration.ofMillis(200)))
                .classify(sections(4))).isInstanceOf(AnalysisFailedException.class);

            assertThat(secondHalfAsked.await(10, TimeUnit.SECONDS)).isTrue();
            assertThat(callThreads).hasSize(3).containsOnly(callThreads.getFirst());
        }
        finally {
            release.countDown();
        }
    }

    private static ChoiceSectionAnalyzer analyzer(ChoiceModel model) {
        return new ChoiceSectionAnalyzer(model, CATEGORIES, TimeBudget.unlimited());
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await(10, TimeUnit.SECONDS);
        }
        catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    private static List<SectionShape> sections(int count) {
        return IntStream.range(0, count).mapToObj(index -> section("s" + index, null)).toList();
    }

    private static SectionShape section(String id, String parentId) {
        return new SectionShape(id, parentId, "title " + id, List.of("label"), List.of(ControlKind.TEXT), false);
    }

    private record Call(Map<String, Map<String, Object>> sections, List<String> questionIds) {
    }

    /** 질문 수가 한도를 넘거나 늘 넘는 질문이 들어 있으면 토큰 초과를 던지고, 아니면 질문마다 같은 답을 준다. */
    private static class RecordingModel implements ChoiceModel {

        static final String CHOICE = "EDUCATION";

        private final int limit;
        private final Set<String> alwaysExceeding;
        private final List<Call> calls = new ArrayList<>();

        RecordingModel(int limit, Set<String> alwaysExceeding) {
            this.limit = limit;
            this.alwaysExceeding = alwaysExceeding;
        }

        static double confidence(String questionId) {
            return 0.5 + Integer.parseInt(questionId.substring("section_".length())) / 1000.0;
        }

        @Override
        @SuppressWarnings("unchecked")
        public Answers answer(Object state, Map<String, Question> questions) {
            Map<String, Map<String, Object>> sections =
                (Map<String, Map<String, Object>>) ((Map<String, Object>) state).get("sections");
            calls.add(new Call(sections, List.copyOf(questions.keySet())));
            if (questions.size() > limit || questions.keySet().stream().anyMatch(alwaysExceeding::contains)) {
                throw new TokenLimitExceededException();
            }
            Map<String, Judgement> answers = new LinkedHashMap<>();
            questions.keySet().forEach(id -> answers.put(id, Judgement.of(CHOICE, confidence(id), Map.of())));
            return Answers.of(provider(), answers);
        }

        @Override
        public Map<String, String> choose(Object state, Map<String, Question> questions) {
            throw new UnsupportedOperationException();
        }

        @Override
        public String provider() {
            return "fake";
        }

        @Override
        public String model() {
            return "fake";
        }
    }
}
