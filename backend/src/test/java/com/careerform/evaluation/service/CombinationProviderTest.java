package com.careerform.evaluation.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.careerform.ai.model.ChoiceModel;
import com.careerform.evaluation.service.EvaluationProviders.Provider;

@DisplayName("하는 일마다 다른 모델을 쓰는 평가 조합")
class CombinationProviderTest {

    private final List<String> calls = new ArrayList<>();
    private final EvaluationProviders providers = new EvaluationProviders(List.of(provider("a"), provider("b"), provider("c")));

    @Test
    @DisplayName("조합은 이름으로만 찾고, 기본 공급자와 자동 평가가 쓰는 목록에는 넣지 않는다")
    void isFoundOnlyByName() {
        assertThat(providers.all()).extracting(Provider::name).containsExactly("a", "b", "c");
        assertThat(providers.find("combo").orElseThrow().models()).hasSize(27 - 3)
            .contains("a/m+b/m+c/m").doesNotContain("a/m+a/m+a/m");
        assertThat(new EvaluationProviders(List.of(provider("a"))).find("combo")).isEmpty();
    }

    @Test
    @DisplayName("섹션 분류, 버튼·선택 결정, 칸 매핑을 각각 고른 모델에 묻는다")
    void routesEachTaskToItsModel() {
        ChoiceModel model = providers.find("combo").orElseThrow().model().apply("a/m+b/m+c/m");

        model.answer(Map.of("sections", Map.of()), Map.of());
        model.choose(Map.of("decision", Map.of()), Map.of());
        model.answer(Map.of("section", Map.of(), "fields", Map.of()), Map.of());

        assertThat(calls).containsExactly("a:answer", "b:choose", "c:answer");
        assertThat(model.provider()).isEqualTo("combo");
    }

    @Test
    @DisplayName("결과에 영향을 주는 공급자 설정을 공급자 이름을 붙여 남긴다")
    void keepsSettingsOfEveryProvider() {
        assertThat(providers.find("combo").orElseThrow().settings())
            .containsEntry("a.timeout-ms", "8000").containsEntry("c.timeout-ms", "8000");
    }

    private Provider provider(String name) {
        return Provider.of(name, List.of("m"), Map.of("timeout-ms", "8000"), List.of(), model -> new ChoiceModel() {
            @Override
            public Answers answer(Object state, Map<String, Question> questions) {
                calls.add(name + ":answer");
                return new Answers(name, Map.of());
            }

            @Override
            public Map<String, String> choose(Object state, Map<String, Question> questions) {
                calls.add(name + ":choose");
                return Map.of();
            }

            @Override
            public String provider() {
                return name;
            }

            @Override
            public String model() {
                return model;
            }
        });
    }
}
