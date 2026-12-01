package com.careerform.formanalysis.infrastructure.ai.jev.client;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.careerform.formanalysis.exception.ResolverException;
import com.careerform.formanalysis.infrastructure.ai.jev.client.JevClient.Choice;
import com.careerform.formanalysis.infrastructure.ai.jev.client.JevClient.Judgement;
import com.careerform.formanalysis.infrastructure.ai.jev.client.JevWire.Answer;
import com.careerform.formanalysis.infrastructure.ai.jev.client.JevWire.Response;

/** 응답이 요청과 맞는지 검증하고 고른 선택지나 판단으로 읽는다. */
public final class JevResponseReader {

    /** 응답을 거부한 이유를 기존 로거 이름으로 남긴다. */
    private static final Logger log = LoggerFactory.getLogger(JevClient.class);
    private static final double CHOOSE_PROBABILITY_SUM_TOLERANCE = 0.01;
    private static final double ANSWER_PROBABILITY_SUM_TOLERANCE = 0.05;
    /** 0.95·1.05 같은 허용 경계가 이진 부동소수점 오차(약 4e-17)로 거부되지 않게 하는 여유다. */
    private static final double PROBABILITY_SUM_EPSILON = 1e-9;

    private final double minConfidence;

    public JevResponseReader(double minConfidence) {
        this.minConfidence = minConfidence;
    }

    /** 모델 이름, 질문 전체에 대한 답, 0 이상의 토큰 사용량이 모두 있어야 한다. */
    public static boolean validEnvelope(Response output, Map<String, Choice> questions) {
        return output.model() != null
            && !output.model().isBlank()
            && output.answers() != null
            && output.answers().keySet().equals(questions.keySet())
            && output.usage() != null
            && output.usage().inputTokens() != null
            && output.usage().outputTokens() != null
            && output.usage().inputTokens() >= 0
            && output.usage().outputTokens() >= 0;
    }

    /** 고른 선택지와 확률 목록이 질문의 선택지와 맞고 모든 값이 0~1 사이여야 한다. 확률 합은 따로 본다. */
    private static boolean validAnswer(Answer answer, Choice question) {
        return answer != null
            && "choice".equals(answer.type())
            && answer.choice() != null
            && question.criteria().containsKey(answer.choice())
            && answer.probabilities() != null
            && answer.probabilities().keySet().equals(question.criteria().keySet())
            && answer.confidence() != null
            && validProbability(answer.confidence())
            && answer.probabilities().values().stream().allMatch(p -> p != null && validProbability(p));
    }

    private static double probabilitySum(Answer answer) {
        return answer.probabilities().values().stream().mapToDouble(Double::doubleValue).sum();
    }

    private static boolean sumsToOne(double sum, double tolerance) {
        return Math.abs(sum - 1) <= tolerance + PROBABILITY_SUM_EPSILON;
    }

    private static boolean validProbability(double value) {
        return Double.isFinite(value) && value >= 0 && value <= 1;
    }

    public Map<String, String> select(Response output, Map<String, Choice> questions) {
        Map<String, String> selected = new LinkedHashMap<>();
        for (Map.Entry<String, Choice> entry : questions.entrySet()) {
            Answer answer = output.answers().get(entry.getKey());
            if (!validAnswer(answer, entry.getValue()) || !sumsToOne(probabilitySum(answer), CHOOSE_PROBABILITY_SUM_TOLERANCE)) {
                throw JevClient.unavailable();
            }
            String choice = confidentChoiceOrAbstain(answer);
            selected.put(entry.getKey(), choice);
            log.info(
                "[JEV] 분류 결과 question={} choice={} confidence={} selected={} probabilities={}",
                entry.getKey(),
                answer.choice(),
                answer.confidence(),
                choice,
                answer.probabilities()
            );
        }
        return selected;
    }

    /** 고른 선택지의 확률이 단독 최고이고 확신도가 기준 이상일 때만 그 선택지, 아니면 기권이다. */
    private String confidentChoiceOrAbstain(Answer answer) {
        double probability = answer.probabilities().get(answer.choice());
        boolean uniqueWinner = answer.probabilities().entrySet().stream()
            .filter(option -> !option.getKey().equals(answer.choice()))
            .allMatch(option -> option.getValue() < probability);
        return uniqueWinner && answer.confidence() >= minConfidence ? answer.choice() : JevClient.ABSTAIN;
    }

    public static Map<String, Judgement> judgements(Response output, Map<String, Choice> questions) {
        Map<String, Judgement> judgements = new LinkedHashMap<>();
        for (Map.Entry<String, Choice> entry : questions.entrySet()) {
            Answer answer = output.answers().get(entry.getKey());
            if (!validAnswer(answer, entry.getValue())) {
                throw invalid("ANSWER");
            }
            double sum = probabilitySum(answer);
            if (!sumsToOne(sum, ANSWER_PROBABILITY_SUM_TOLERANCE)) {
                throw invalid(String.format(Locale.ROOT, "PROBABILITY_SUM sum=%.4f options=%d",
                    sum, answer.probabilities().size()));
            }
            judgements.put(entry.getKey(), new Judgement(answer.choice(), answer.confidence(), answer.probabilities()));
        }
        return judgements;
    }

    public static ResolverException invalid(String reason) {
        log.warn("JEV_INVALID_RESPONSE reason={}", reason);
        return JevClient.unavailable();
    }
}
