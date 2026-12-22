package com.careerform.ai.model;

import java.util.Map;

/**
 * 객관식 형식의 모델 포트. 질문마다 선택지(criteria, ABSTAIN 포함) 중 하나를 고르게 한다.
 * 질문과 선택지는 호출한 쪽이 만들고, 구현(공급자)은 전송과 응답 검증만 맡는다.
 * 실패는 {@link AnalysisFailedException}, 입력 한도 초과는
 * {@link TokenLimitExceededException}로 알린다.
 */
public interface ChoiceModel {

    String ABSTAIN = "ABSTAIN";

    /**
     * 공급자가 고른 답과 확신도를 그대로 돌려준다(확신도 컷 없음). 판단은 호출한 쪽이 한다.
     * 답과 함께 실제로 답한 공급자를 알려 준다. 폴백으로 다른 공급자가 답했으면 그 공급자의 이름이다.
     */
    Answers answer(Object state, Map<String, Question> questions);

    /** 공급자의 확신도 기준을 통과한 답만 돌려주고 나머지는 ABSTAIN이다. */
    Map<String, String> choose(Object state, Map<String, Question> questions);

    /** 공급자 이름(예: jev, openai). 호출한 쪽이 기록과 비교에 쓴다. */
    String provider();

    /** 요청에 쓰는 모델 이름. */
    String model();

    /**
     * 질문별 답과 그 답을 준 공급자. 이 모델의 {@link #provider()}와 다르면 폴백 모델이 답한 것이다.
     * 호출한 쪽은 이 값으로 답을 저장해도 되는지 판단한다.
     */
    record Answers(String provider, Map<String, Judgement> judgements) {

        public static Answers of(String provider, Map<String, Judgement> judgements) {
            return new Answers(provider, judgements);
        }

        public Judgement get(String questionId) {
            return judgements.get(questionId);
        }
    }

    record Question(String instructions, Map<String, String> criteria) {
        public Question {
            criteria = Map.copyOf(criteria);
        }

        public static Question of(String instructions, Map<String, String> criteria) {
            return new Question(instructions, criteria);
        }
    }

    /** {@code probabilities}는 공급자가 선택지별 확률을 주지 않으면 비어 있다. */
    record Judgement(String choice, double confidence, Map<String, Double> probabilities) {
        public Judgement {
            probabilities = probabilities == null ? Map.of() : Map.copyOf(probabilities);
        }

        public static Judgement of(String choice, double confidence, Map<String, Double> probabilities) {
            return new Judgement(choice, confidence, probabilities);
        }
    }
}
