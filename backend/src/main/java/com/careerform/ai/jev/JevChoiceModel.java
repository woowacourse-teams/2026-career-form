package com.careerform.ai.jev;

import java.util.Map;

import lombok.RequiredArgsConstructor;

import com.careerform.ai.model.ChoiceModel;

/** JEV typed-question API를 선택 모델 포트로 감싼다. 전송, 검증, 재시도, 측정은 {@link JevClient} 그대로다. */
@RequiredArgsConstructor
public final class JevChoiceModel implements ChoiceModel {

    private final JevClient client;

    @Override
    public String provider() {
        return JevClient.PROVIDER;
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
