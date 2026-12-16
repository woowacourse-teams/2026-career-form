package com.careerform.formanalysis.ai.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.careerform.formanalysis.ai.analyzer.choice.TimeBudget;
import com.careerform.formanalysis.generic.field.domain.FieldMapping;
import com.careerform.formanalysis.ai.analyzer.choice.ChoiceFieldAnalyzer;
import com.careerform.formanalysis.generic.section.application.port.SectionAnalyzer;
import com.careerform.ai.model.ChoiceModel;
import com.careerform.formanalysis.common.domain.SectionCategories;
import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest.Role;
import com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest.TargetKind;
import com.careerform.formanalysis.generic.section.api.dto.request.SectionClassificationRequest.ControlKind;
import com.careerform.formanalysis.generic.GenericFieldsJevHttp;
import com.careerform.formanalysis.ai.analyzer.choice.ChoiceFieldAnalyzers;
import com.careerform.formanalysis.generic.interaction.application.port.InteractionAnalyzer;
import com.careerform.formanalysis.ai.analyzer.choice.ChoiceInteractionAnalyzer;
import com.careerform.formanalysis.ai.analyzer.choice.ChoiceSectionAnalyzer;

@DisplayName("범용 매칭 로직은 공급자 중립 선택 모델 포트만 부른다")
class ChoiceModelPortTest {

    private static final ProfileFields FIELDS = new ProfileFields();
    private static final SectionCategories CATEGORIES = new SectionCategories(FIELDS);

    /** 질문을 기록하고 정해진 답을 돌려주는 공급자. */
    static final class FakeModel implements ChoiceModel {
        final List<Map<String, Question>> answered = new ArrayList<>();
        final List<Map<String, Question>> chosen = new ArrayList<>();
        private final java.util.function.Function<Question, String> pick;

        FakeModel(java.util.function.Function<Question, String> pick) {
            this.pick = pick;
        }

        @Override
        public String provider() {
            return "fake";
        }

        @Override
        public String model() {
            return "fake-1";
        }

        @Override
        public Answers answer(Object state, Map<String, Question> questions) {
            answered.add(questions);
            Map<String, Judgement> result = new LinkedHashMap<>();
            questions.forEach((id, question) -> result.put(id, new Judgement(pick.apply(question), 0.9, Map.of())));
            return new Answers(provider(), result);
        }

        @Override
        public Map<String, String> choose(Object state, Map<String, Question> questions) {
            chosen.add(questions);
            Map<String, String> result = new LinkedHashMap<>();
            questions.forEach((id, question) -> result.put(id, pick.apply(question)));
            return result;
        }
    }

    @Test
    @DisplayName("섹션 분류는 섹션마다 범주 선택지와 ABSTAIN이 있는 질문 하나를 보내고 답을 범주로 돌려준다")
    void classifiesSectionsThroughPort() {
        FakeModel model = new FakeModel(question -> "EDUCATION");
        ChoiceSectionAnalyzer sectionAnalyzer = new ChoiceSectionAnalyzer(model, CATEGORIES, TimeBudget.unlimited());

        var result = sectionAnalyzer.classify(List.of(new SectionAnalyzer.SectionShape("s1", null, "학력",
            List.of("학교명"), List.of(ControlKind.TEXT), true)));

        assertThat(result.get("s1").category()).isEqualTo("EDUCATION");
        assertThat(result.get("s1").confidence()).isEqualTo(0.9);
        assertThat(model.answered).hasSize(1);
        assertThat(model.answered.getFirst().values()).allSatisfy(question ->
            assertThat(question.criteria()).containsKeys(ChoiceModel.ABSTAIN, "EDUCATION", "PERSONAL"));
    }

    @Test
    @DisplayName("필드 매핑은 같은 포트의 answer로 칸을 묻고 ABSTAIN은 매핑 없음으로 바꾼다")
    void mapsFieldsThroughPort() {
        FakeModel model = new FakeModel(question -> question.criteria().containsKey("personal.personal.birthDate")
            ? "personal.personal.birthDate" : ChoiceModel.ABSTAIN);
        ChoiceFieldAnalyzer fieldAnalyzer = ChoiceFieldAnalyzers.of(model, FIELDS, CATEGORIES, 1, 5);

        var resolution = fieldAnalyzer.resolve(GenericFieldsJevHttp.request("example.com", List.of(
            GenericFieldsJevHttp.section("s1", "PERSONAL", List.of(GenericFieldsJevHttp.field("c1", "생년월일"))))));

        assertThat(model.answered).isNotEmpty();
        assertThat(resolution.mappings().values()).extracting(FieldMapping::profileFieldKey)
            .containsOnly("personal.personal.birthDate");
        assertThat(resolution.modelCalls()).isEqualTo(model.answered.size());
    }

    @Test
    @DisplayName("버튼·선택지 결정은 같은 포트의 choose로 묻고 학력 단계 질문도 지원한다")
    void decidesInteractionsThroughPort() {
        FakeModel model = new FakeModel(question -> question.criteria().keySet().stream()
            .filter(key -> !ChoiceModel.ABSTAIN.equals(key)).findFirst().orElseThrow());
        ChoiceInteractionAnalyzer interactionAnalyzer = new ChoiceInteractionAnalyzer(model, TimeBudget.unlimited());

        var resolution = interactionAnalyzer.decide(new InteractionAnalyzer.Batch(2, List.of(
            new InteractionAnalyzer.Decision("rowKind0", Role.ROW_KIND_OPTION, null,
                List.of(new InteractionAnalyzer.Candidate("rowKind0-option1",
                    com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest.Element.SELECT,
                    com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest.Control.OPTION,
                    com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest.Visibility.VISIBLE, false, false, false,
                    com.careerform.formanalysis.generic.interaction.api.dto.request.InteractionDecisionRequest.RelationToTarget.SAME_REPEAT_ROW,
                    List.of(new InteractionAnalyzer.SemanticLabel("label", "고등학교")), false)),
                TargetKind.HIGH_SCHOOL))));

        assertThat(model.chosen).hasSize(1);
        assertThat(resolution.results()).singleElement()
            .isInstanceOfSatisfying(InteractionAnalyzer.Selected.class,
                selected -> assertThat(selected.candidateId()).isEqualTo("rowKind0-option1"));
    }
}
