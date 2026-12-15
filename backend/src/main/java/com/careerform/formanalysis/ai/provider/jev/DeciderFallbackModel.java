package com.careerform.formanalysis.ai.provider.jev;

import java.util.Map;
import java.util.Optional;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.RequiredArgsConstructor;

import com.careerform.ai.model.ChoiceModel;
import com.careerform.ai.model.FailureKind;
import com.careerform.ai.model.ModelCallFailedException;
import com.careerform.ai.perplexity.DeciderChoiceModel;

/**
 * JEV가 답하지 못할 때 대신 묻는 Perplexity Decider. 재시도와 서킷 값은 설정의
 * {@code resilience4j.retry.instances.decider}와 {@code resilience4j.circuitbreaker.instances.decider}다.
 * 더 넘길 곳이 없으므로 실패는 그대로 올리고, 서킷이 열려 있으면 부르지 않고 실패한다.
 * {@link FallbackConfiguration}이 폴백을 켠 환경에서만 빈으로 만든다.
 */
@RequiredArgsConstructor
public class DeciderFallbackModel implements ChoiceModel {

    public static final String CIRCUIT = "decider";

    private final DeciderChoiceModel decider;

    @Override
    @Retry(name = CIRCUIT, fallbackMethod = "answerRejected")
    @CircuitBreaker(name = CIRCUIT)
    public Map<String, Judgement> answer(Object state, Map<String, Question> questions) {
        return decider.answer(state, questions);
    }

    @Override
    @Retry(name = CIRCUIT, fallbackMethod = "chooseRejected")
    @CircuitBreaker(name = CIRCUIT)
    public Map<String, String> choose(Object state, Map<String, Question> questions) {
        return decider.choose(state, questions);
    }

    @Override
    public String provider() {
        return decider.provider();
    }

    @Override
    public String model() {
        return decider.model();
    }

    private Map<String, Judgement> answerRejected(
        Object state,
        Map<String, Question> questions,
        CallNotPermittedException open
    ) {
        throw circuitOpen(open);
    }

    private Map<String, String> chooseRejected(
        Object state,
        Map<String, Question> questions,
        CallNotPermittedException open
    ) {
        throw circuitOpen(open);
    }

    private static ModelCallFailedException circuitOpen(CallNotPermittedException open) {
        return new ModelCallFailedException("서킷이 열려 있어 Decider를 부르지 않았습니다",
            FailureKind.PROVIDER_UNREACHABLE, Optional.empty(), open);
    }
}
