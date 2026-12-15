package com.careerform.ai.jev;

import java.util.Map;

import com.careerform.ai.model.ChoiceModel.Judgement;
import com.careerform.ai.model.ChoiceModel.Question;
import com.careerform.ai.jev.JevExchange.Response;

/**
 * JEV 호출을 추적에 남기는 훅. 무엇을 남겨도 되는지는 질문을 만든 쪽이 알기 때문에 앱이 구현한다.
 * 클라이언트는 요청을 보내기 전에 시작하고, 성공·실패와 상관없이 한 번 끝낸다.
 * 구현은 예외를 던지지 않아야 한다. 추적 실패가 호출 실패가 되면 안 된다.
 */
public interface JevCallTracing {

    JevCallTracing NONE = new JevCallTracing() {
        @Override
        public Trace beginChoose(Object state, Map<String, Question> questions) {
            return Trace.NONE;
        }

        @Override
        public Trace beginAnswer(Object state, Map<String, Question> questions) {
            return Trace.NONE;
        }
    };

    /** {@link JevClient#choose} 호출을 시작한다. */
    Trace beginChoose(Object state, Map<String, Question> questions);

    /** {@link JevClient#answer} 호출을 시작한다. */
    Trace beginAnswer(Object state, Map<String, Question> questions);

    /**
     * 시작한 추적 하나. 응답이 없으면 output은 null이다.
     * {@code failureDiagnostic}은 클라이언트가 실패 원인을 닫힌 어휘로 분류한 이름이고, 성공이면 null이다.
     * 값은 {@code TOKEN_LIMIT}, {@code TIMEOUT}, {@code CONNECTION_NETWORK}, {@code HTTP_ERROR},
     * {@code INVALID_RESPONSE_DATA} 중 하나다.
     */
    interface Trace {

        Trace NONE = new Trace() {
        };

        default void completeChoose(
            Response output,
            Map<String, String> selected,
            RuntimeException failure,
            String failureDiagnostic,
            Integer httpStatus
        ) {
        }

        default void completeAnswer(
            Response output,
            Map<String, Judgement> judgements,
            RuntimeException failure,
            String failureDiagnostic,
            Integer httpStatus
        ) {
        }
    }
}
