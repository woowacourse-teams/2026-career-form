package com.careerform.formanalysis.ai.analyzer.choice;

import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.item;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.request;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.section;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.sectionWithItems;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.text;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.careerform.ai.model.AnalysisFailedException;
import com.careerform.ai.model.ChoiceModel;
import com.careerform.ai.model.ChoiceModel.Answers;
import com.careerform.ai.model.ChoiceModel.Judgement;
import com.careerform.ai.model.ChoiceModel.Question;
import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.common.domain.SectionCategories;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.generic.field.domain.decision.Reason;
import com.careerform.formanalysis.generic.field.domain.FieldMapping;
import com.careerform.formanalysis.generic.field.domain.FieldMappings;

@DisplayName("범용 칸 분석기의 섹션별 완답 여부와 정한 칸 건너뛰기")
class ChoiceFieldAnalyzerSectionTest {

    private static final String PRIMARY = "primary";
    private static final String COMPANY = "careers.career.companyName";
    private static final ProfileFields FIELDS = new ProfileFields();
    private static final SectionCategories CATEGORIES = new SectionCategories(FIELDS);
    private static final GenericFieldsRequest TWO_SECTIONS = request(
        section("career", "경력", "CAREER", text("company", "회사명"), text("role", "직무")),
        section("project", "프로젝트", "PROJECT", text("project", "프로젝트명")));

    private final ScriptedModel model = new ScriptedModel();

    @Test
    @DisplayName("주 공급자가 물은 질문에 모두 답한 섹션을 알려 주고 호출 실패가 없다고 알린다")
    void reportsSectionsFullyAnsweredByPrimary() {
        model.script = call -> answerAll(call, PRIMARY);

        FieldMappings result = analyzer(5).resolve(TWO_SECTIONS);

        assertThat(result.completeSections()).containsExactlyInAnyOrder("career", "project");
        assertThat(result.callFailed()).isFalse();
    }

    @Test
    @DisplayName("답이 빠진 칸이 있는 섹션은 완답이 아니다")
    void sectionWithMissingAnswerIsNotComplete() {
        model.script = call -> {
            Map<String, Judgement> answers = new HashMap<>(answerAll(call, PRIMARY).judgements());
            if (inCareer(call)) {
                answers.remove("field_1");
            }
            return Answers.of(PRIMARY, answers);
        };

        FieldMappings result = analyzer(5).resolve(TWO_SECTIONS);

        assertThat(result.completeSections()).containsExactly("project");
        assertThat(result.mappings().get("role")).isEqualTo(new FieldMapping(null, 0.0, true, null));
    }

    @Test
    @DisplayName("공급자 호출이 실패한 섹션은 완답이 아니고 호출 실패가 있었다고 알린다")
    void failedSectionIsNotComplete() {
        model.script = call -> {
            if (inCareer(call)) {
                throw new AnalysisFailedException("synthetic failure");
            }
            return answerAll(call, PRIMARY);
        };

        FieldMappings result = analyzer(5).resolve(TWO_SECTIONS);

        assertThat(result.completeSections()).containsExactly("project");
        assertThat(result.callFailed()).isTrue();
        assertThat(result.mappings().get("company").reason()).isEqualTo(Reason.LLM_UNAVAILABLE);
    }

    @Test
    @DisplayName("대체 모델이 답한 섹션은 완답이 아니고 호출 실패가 있었다고 알린다")
    void sectionAnsweredByFallbackIsNotComplete() {
        model.script = call -> answerAll(call, inCareer(call) ? "fallback" : PRIMARY);

        FieldMappings result = analyzer(5).resolve(TWO_SECTIONS);

        assertThat(result.completeSections()).containsExactly("project");
        assertThat(result.callFailed()).isTrue();
        assertThat(result.mappings().get("company").profileFieldKey()).isEqualTo(COMPANY);
    }

    @Test
    @DisplayName("묶음 하나만 대체 모델이 답해도 그 섹션은 완답이 아니다")
    void oneFallbackBatchMakesSectionIncomplete() {
        model.script = call -> answerAll(call, call.questions().containsKey("field_0") ? PRIMARY : "fallback");

        FieldMappings result = analyzer(1).resolve(request(
            section("career", "경력", "CAREER", text("company", "회사명"), text("role", "직무"))));

        assertThat(model.calls).hasSize(2);
        assertThat(result.completeSections()).isEmpty();
    }

    @Test
    @DisplayName("시한 안에 끝나지 못한 섹션은 완답이 아니고 호출 실패가 있었다고 알린다")
    void unfinishedSectionIsNotComplete() {
        model.script = call -> {
            try {
                Thread.sleep(5_000);
            }
            catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new AnalysisFailedException("synthetic interruption");
            }
            return answerAll(call, PRIMARY);
        };
        ChoiceFieldAnalyzer limited = new ChoiceFieldAnalyzer(model, CATEGORIES, FIELDS, 4, 5,
            TimeBudget.of(Duration.ofMillis(200)));

        FieldMappings result = limited.resolve(TWO_SECTIONS);

        assertThat(result.completeSections()).isEmpty();
        assertThat(result.callFailed()).isTrue();
    }

    @Test
    @DisplayName("정한 칸은 묻지 않고 같은 섹션의 칸 관찰값은 그대로 보낸다")
    void decidedFieldsAreNotAskedButStillObserved() {
        model.script = call -> answerAll(call, PRIMARY);
        GenericFieldsRequest request = request(section("career", "경력", "CAREER",
            text("company", "회사명"), text("role", "직무"), text("team", "부서")));

        FieldMappings result = analyzer(5).resolveUndecided(request, Set.of("role"));

        assertThat(model.calls).hasSize(1);
        assertThat(model.calls.getFirst().questions()).containsOnlyKeys("field_0", "field_2");
        assertThat(observedFields(model.calls.getFirst())).containsOnlyKeys("field_0", "field_1", "field_2");
        assertThat(result.mappings().get("role")).isEqualTo(new FieldMapping(null, 0.0, true, null));
        assertThat(result.mappings().get("company").profileFieldKey()).isEqualTo(COMPANY);
        assertThat(result.completeSections()).containsExactly("career");
    }

    @Test
    @DisplayName("섹션의 모든 칸이 정해졌으면 그 섹션은 공급자를 부르지 않는다")
    void fullyDecidedSectionMakesNoCall() {
        model.script = call -> answerAll(call, PRIMARY);

        FieldMappings result = analyzer(5).resolveUndecided(TWO_SECTIONS, Set.of("company", "role"));

        assertThat(model.calls).hasSize(1);
        assertThat(inCareer(model.calls.getFirst())).isFalse();
        assertThat(result.modelCalls()).isEqualTo(1);
        assertThat(result.mappings().get("company")).isEqualTo(new FieldMapping(null, 0.0, true, null));
        assertThat(result.mappings().get("role")).isEqualTo(new FieldMapping(null, 0.0, true, null));
        assertThat(result.completeSections()).containsExactly("project");
        assertThat(result.callFailed()).isFalse();
    }

    @Test
    @DisplayName("묻는 묶음은 정한 칸을 뺀 질문으로 만든다")
    void batchesAreBuiltFromUndecidedQuestions() {
        model.script = call -> answerAll(call, PRIMARY);
        GenericFieldsRequest request = request(section("career", "경력", "CAREER",
            text("a", "회사명"), text("b", "직무"), text("c", "부서"), text("d", "직급"), text("e", "입사일"),
            text("f", "퇴사일")));

        analyzer(5).resolveUndecided(request, Set.of("b", "c"));

        assertThat(model.calls).hasSize(1);
        assertThat(model.calls.getFirst().questions()).containsOnlyKeys("field_0", "field_3", "field_4", "field_5");
    }

    @Test
    @DisplayName("모양이 같은 반복 줄이 질문을 같이 쓰면 한 줄만 정해져도 그 질문을 묻는다")
    void sharedQuestionIsAskedWhileAnyRowIsUndecided() {
        model.script = call -> answerAll(call, PRIMARY);
        GenericFieldsRequest request = request(sectionWithItems("career", "경력", "CAREER",
            item("row-1", "career-rows", text("company-1", "회사명")),
            item("row-2", "career-rows", text("company-2", "회사명"))));

        FieldMappings oneRowDecided = analyzer(5).resolveUndecided(request, Set.of("company-1"));

        assertThat(model.calls).hasSize(1);
        assertThat(oneRowDecided.mappings().get("company-2").profileFieldKey()).isEqualTo(COMPANY);

        model.calls.clear();
        analyzer(5).resolveUndecided(request, Set.of("company-1", "company-2"));

        assertThat(model.calls).isEmpty();
    }

    @Test
    @DisplayName("정한 칸이 없으면 전체를 묻는 것과 같은 요청을 보낸다")
    void withoutDecidedFieldsRequestsAreUnchanged() {
        model.script = call -> answerAll(call, PRIMARY);

        FieldMappings all = analyzer(5).resolve(TWO_SECTIONS);
        List<Call> first = List.copyOf(model.calls);
        model.calls.clear();
        FieldMappings undecided = analyzer(5).resolveUndecided(TWO_SECTIONS, Set.of());

        assertThat(undecided).isEqualTo(all);
        assertThat(model.calls).containsExactlyInAnyOrderElementsOf(first);
    }

    private ChoiceFieldAnalyzer analyzer(int fieldBatchSize) {
        return ChoiceFieldAnalyzers.of(model, FIELDS, CATEGORIES, 1, fieldBatchSize);
    }

    private static Answers answerAll(Call call, String provider) {
        Map<String, Judgement> answers = new HashMap<>();
        call.questions().keySet().forEach(id -> answers.put(id, Judgement.of(COMPANY, 0.9, Map.of())));
        return Answers.of(provider, answers);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> observedFields(Call call) {
        return (Map<String, Object>) call.state().get("fields");
    }

    private static boolean inCareer(Call call) {
        return String.valueOf(call.state().get("section")).contains("CAREER");
    }

    /** 부른 내용을 적어 두고 정해 둔 대로 답하는 모델. */
    private static final class ScriptedModel implements ChoiceModel {

        private final List<Call> calls = new CopyOnWriteArrayList<>();
        private Function<Call, Answers> script;

        @Override
        public Answers answer(Object state, Map<String, Question> questions) {
            Call call = Call.of(state, questions);
            calls.add(call);
            return script.apply(call);
        }

        @Override
        public Map<String, String> choose(Object state, Map<String, Question> questions) {
            throw new UnsupportedOperationException();
        }

        @Override
        public String provider() {
            return PRIMARY;
        }

        @Override
        public String model() {
            return "scripted";
        }
    }

    /** 모델이 받은 호출 하나. */
    private record Call(Map<String, Object> state, Map<String, Question> questions) {

        @SuppressWarnings("unchecked")
        private static Call of(Object state, Map<String, Question> questions) {
            return new Call(Map.copyOf((Map<String, Object>) state), Map.copyOf(questions));
        }
    }
}
