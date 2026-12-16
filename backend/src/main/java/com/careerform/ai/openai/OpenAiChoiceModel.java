package com.careerform.ai.openai;

import java.util.Map;
import java.util.TreeMap;

import lombok.RequiredArgsConstructor;

import com.careerform.ai.model.ChoiceModel;
import com.careerform.ai.model.PromptSource;

/**
 * OpenAI 호환 객관식 API를 선택 모델 포트로 감싼다. 전송, 검증, 재시도, 기록은 {@link OpenAiChoiceClient} 그대로다.
 * 자동 구성으로 만들지 않고 쓰는 쪽이 직접 만든다.
 */
@RequiredArgsConstructor
public final class OpenAiChoiceModel implements ChoiceModel, PromptSource {

    private final OpenAiChoiceClient client;

    /** 같은 전송과 설정으로 모델 이름만 바꾼 사본. */
    public OpenAiChoiceModel withModel(String nextModel) {
        return new OpenAiChoiceModel(client.withModel(nextModel));
    }

    @Override
    public String provider() {
        return client.settings().protocol().provider();
    }

    @Override
    public String model() {
        return client.settings().model();
    }

    public String reasoningEffort() {
        return client.settings().protocol().reasoningEffort();
    }

    @Override
    public String promptSourceId() {
        return "openai-choice-protocol";
    }

    @Override
    public Map<String, String> promptParts() {
        return new TreeMap<>(Map.of("system", client.systemMessage()));
    }

    @Override
    public Answers answer(Object state, Map<String, Question> questions) {
        return new Answers(provider(), client.answer(state, questions));
    }

    @Override
    public Map<String, String> choose(Object state, Map<String, Question> questions) {
        return client.choose(state, questions);
    }
}
