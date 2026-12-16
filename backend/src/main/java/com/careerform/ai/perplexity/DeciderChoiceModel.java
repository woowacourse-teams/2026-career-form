package com.careerform.ai.perplexity;

import java.util.Map;

import lombok.RequiredArgsConstructor;

import com.careerform.ai.model.ChoiceModel;

/** Perplexity Decider를 선택 모델 포트로 감싼다. 전송, 검증, 재시도, 기록은 {@link DeciderClient} 그대로다. */
@RequiredArgsConstructor
public final class DeciderChoiceModel implements ChoiceModel {

    private final DeciderClient client;

    @Override
    public String provider() {
        return DeciderClient.PROVIDER;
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

    /** 같은 연결로 모델 이름만 바꾼 사본. */
    public DeciderChoiceModel withModel(String nextModel) {
        return new DeciderChoiceModel(client.withModel(nextModel));
    }
}
