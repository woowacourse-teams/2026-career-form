package com.careerform.ai.openai;

import java.util.Map;

import lombok.RequiredArgsConstructor;

import com.careerform.ai.model.ChoiceModel;

/** OpenAI Decisions API를 선택 모델 포트로 감싼다. 전송, 검증, 재시도, 기록은 {@link OpenAiDecisionClient} 그대로다. */
@RequiredArgsConstructor
public final class OpenAiDecisionModel implements ChoiceModel {

    private final OpenAiDecisionClient client;

    @Override
    public String provider() {
        return OpenAiDecisionClient.PROVIDER;
    }

    @Override
    public String model() {
        return client.model();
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
