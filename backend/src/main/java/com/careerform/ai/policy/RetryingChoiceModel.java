package com.careerform.ai.policy;

import java.util.Map;

import io.github.resilience4j.retry.Retry;
import lombok.RequiredArgsConstructor;

import com.careerform.ai.model.ChoiceModel;

/**
 * 스프링 빈을 거치지 않고 만든 모델(평가용)에 서비스와 같은 재시도 규칙을 건다.
 * 서비스 경로는 어노테이션으로 걸고, 여기서는 같은 resilience4j 재시도를 코드로 씌운다.
 */
@RequiredArgsConstructor
public final class RetryingChoiceModel implements ChoiceModel {

    private final ChoiceModel model;
    private final Retry retry;

    @Override
    public Map<String, Judgement> answer(Object state, Map<String, Question> questions) {
        return retry.executeSupplier(() -> model.answer(state, questions));
    }

    @Override
    public Map<String, String> choose(Object state, Map<String, Question> questions) {
        return retry.executeSupplier(() -> model.choose(state, questions));
    }

    @Override
    public String provider() {
        return model.provider();
    }

    @Override
    public String model() {
        return model.model();
    }
}
