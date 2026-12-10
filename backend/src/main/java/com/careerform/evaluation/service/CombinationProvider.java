package com.careerform.evaluation.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.careerform.ai.model.ChoiceModel;
import com.careerform.ai.model.PromptSource;
import com.careerform.evaluation.service.EvaluationProviders.Provider;

/**
 * 하는 일마다 다른 모델을 쓰는 조합을 한 공급자로 낸다. 모델 이름은 섹션 분류, 버튼·선택 결정, 칸 매핑 모델을 이 순서로 이은
 * "공급자/모델+공급자/모델+공급자/모델"이다. 세 모델이 모두 같으면 조합이 아니므로 뺀다.
 */
final class CombinationProvider {

    static final String NAME = "combo";
    private static final String SEPARATOR = "+";
    /** 섹션 분류 질문의 state에만 있는 키({@code ChoiceSectionAnalyzer}). */
    private static final String SECTION_STATE = "sections";

    private CombinationProvider() {
    }

    static Provider of(List<Provider> providers) {
        Map<String, ChoiceModelSource> sources = new LinkedHashMap<>();
        Map<String, String> settings = new LinkedHashMap<>();
        List<PromptSource> prompts = new ArrayList<>();
        for (Provider provider : providers) {
            provider.models().forEach(model -> sources.put(provider.name() + "/" + model,
                () -> provider.model().apply(model)));
            provider.settings().forEach((key, value) -> settings.put(provider.name() + "." + key, value));
            prompts.addAll(provider.promptSources());
        }
        return Provider.of(NAME, combinations(List.copyOf(sources.keySet())), settings, prompts,
            name -> combine(name, sources));
    }

    private static List<String> combinations(List<String> models) {
        List<String> combinations = new ArrayList<>();
        for (String sections : models) {
            for (String interactions : models) {
                for (String fields : models) {
                    if (!(sections.equals(interactions) && interactions.equals(fields))) {
                        combinations.add(String.join(SEPARATOR, sections, interactions, fields));
                    }
                }
            }
        }
        return combinations;
    }

    private static ChoiceModel combine(String name, Map<String, ChoiceModelSource> sources) {
        String[] parts = name.split("\\+");
        return new Combination(name, sources.get(parts[0]).create(), sources.get(parts[1]).create(),
            sources.get(parts[2]).create());
    }

    @FunctionalInterface
    private interface ChoiceModelSource {
        ChoiceModel create();
    }

    private record Combination(String model, ChoiceModel sections, ChoiceModel interactions, ChoiceModel fields)
        implements ChoiceModel {

        @Override
        public Map<String, Judgement> answer(Object state, Map<String, Question> questions) {
            boolean classifying = state instanceof Map<?, ?> map && map.containsKey(SECTION_STATE);
            return (classifying ? sections : fields).answer(state, questions);
        }

        @Override
        public Map<String, String> choose(Object state, Map<String, Question> questions) {
            return interactions.choose(state, questions);
        }

        @Override
        public String provider() {
            return NAME;
        }
    }
}
