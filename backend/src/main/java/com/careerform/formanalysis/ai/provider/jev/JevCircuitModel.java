package com.careerform.formanalysis.ai.provider.jev;

import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Component;

import com.careerform.ai.jev.JevChoiceModel;
import com.careerform.ai.model.ChoiceModel;
import com.careerform.ai.model.FailureKind;
import com.careerform.ai.model.ModelCallFailedException;
import com.careerform.formanalysis.ai.config.AnalysisProviderConditions.UsesJev;

/**
 * JEV 호출에 서킷을 걸고, 답하지 못하면 폴백 모델에 같은 질문을 넘긴다. 서킷 값은 {@code resilience4j.circuitbreaker.instances.jev}다.
 * 넘길지는 실패 종류({@link FailureKind#fallbackTarget()})가 정하고, 요청 오류와 입력 토큰 초과는 그대로 올린다.
 * 폴백 모델이 없으면(기본) 실패를 그대로 올리고, 서킷이 열려 있으면 JEV를 부르지 않고 실패한다.
 * 어노테이션은 스프링 프록시로 동작하므로 이 빈을 주입받아 불러야 한다.
 */
@Component
@Conditional(UsesJev.class)
@RequiredArgsConstructor
public class JevCircuitModel implements ChoiceModel {

    public static final String CIRCUIT = "jev";

    private static final Logger log = LoggerFactory.getLogger(JevCircuitModel.class);

    private final JevChoiceModel jev;
    private final Optional<DeciderFallbackModel> fallback;

    @Override
    @CircuitBreaker(name = CIRCUIT, fallbackMethod = "answerByFallback")
    public Map<String, Judgement> answer(Object state, Map<String, Question> questions) {
        return jev.answer(state, questions);
    }

    @Override
    @CircuitBreaker(name = CIRCUIT, fallbackMethod = "chooseByFallback")
    public Map<String, String> choose(Object state, Map<String, Question> questions) {
        return jev.choose(state, questions);
    }

    @Override
    public String provider() {
        return jev.provider();
    }

    @Override
    public String model() {
        return jev.model();
    }

    private Map<String, Judgement> answerByFallback(
        Object state,
        Map<String, Question> questions,
        ModelCallFailedException failure
    ) {
        return fallBack(failure, model -> model.answer(state, questions));
    }

    private Map<String, Judgement> answerByFallback(
        Object state,
        Map<String, Question> questions,
        CallNotPermittedException open
    ) {
        return fallBack(circuitOpen(open), model -> model.answer(state, questions));
    }

    private Map<String, String> chooseByFallback(
        Object state,
        Map<String, Question> questions,
        ModelCallFailedException failure
    ) {
        return fallBack(failure, model -> model.choose(state, questions));
    }

    private Map<String, String> chooseByFallback(
        Object state,
        Map<String, Question> questions,
        CallNotPermittedException open
    ) {
        return fallBack(circuitOpen(open), model -> model.choose(state, questions));
    }

    private <T> T fallBack(ModelCallFailedException failure, Function<ChoiceModel, T> question) {
        if (!failure.kind().fallbackTarget()) {
            throw failure;
        }
        ChoiceModel next = fallback.orElseThrow(() -> failure);
        log.warn("MODEL_FALLBACK from={} to={} kind={}", jev.provider(), next.provider(), failure.kind());
        return question.apply(next);
    }

    private static ModelCallFailedException circuitOpen(CallNotPermittedException open) {
        return new ModelCallFailedException("서킷이 열려 있어 JEV를 부르지 않았습니다",
            FailureKind.PROVIDER_UNREACHABLE, Optional.empty(), open);
    }
}
