package com.careerform.evaluation.domain;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 저장한 호출 결과에서 다시 계산한 실행 보고. 측정 범위:
 * productCall은 작업자가 제품 서비스를 부르고 반환받을 때까지(서버 내부 배치·대기 포함, HTTP 전송 제외),
 * modelAttempt는 모델 HTTP 전송 직전부터 전체 응답 수신까지, flow는 자동기입 1번(처음 화면 준비 + 펼쳐진 화면 하나, 이전 데이터셋은 사례 하나)의 호출 시간 합이다.
 * 처리량은 완료 호출 수 ÷ 실행 경과 초다. 관측하지 못한 값은 null이며 0으로 채우지 않는다.
 * 키 TOTAL, 시점(PREPARATION, MAPPING), 하는 일(SECTION_CLASSIFY, INTERACTION_DECISION, GENERIC_FIELDS). {@code scoringVersion}은 이 보고를 계산한 현재 채점식이며, 실행 등록 때 기록한
 * 채점식과 다를 수 있다. {@code repetitions}는 반복마다 따로 계산한 항목 단위 정확도로, 같은 입력에서 점수가 얼마나
 * 흔들리는지 보이고, 자동기입 점수도 반복마다 따로 낸다. {@code autofill}은 저장한 칸 매핑 답을 실행 때의 정답과
 * 다시 비교해 사용자 화면 기준으로 나눈 합계와 점수이며, 정답을 찾을 수 없거나 칸 매핑 결과가 없으면 null이다.
 * {@code scores}는 단계별(TOTAL·PREPARATION·MAPPING) 점수다. 같은 식(정밀도를 중시한 F0.5)으로 내며 칸 매핑은 확신도 0.8
 * 기준, 나머지 질문은 답 그대로 나눈다. TOTAL은 모델이 분류한 섹션으로 물은 칸 매핑에 버튼·선택 결정을 더한 값이고 기록 전 실행에는 없다.
 * {@code autofill}은 정답 섹션으로 물은 칸 매핑만의 결과다.
 * {@code itemsByCall}은 항목 판정 합계를 "단계/호출 종류"(예: PREPARATION/SECTION_CLASSIFY)별로 나눈 것으로, 화면의
 * 준비·매핑 탭이 쓴다. 버튼·선택 결정 오답은 TOTAL에 결정 하나의 무게로만 반영된다(저장한 화면으로 평가해 뒤 화면은 그대로다).
 */
public record RunReport(
    RunAggregate quality,
    Map<String, StagePerformance> performance,
    Map<String, Tokens> tokens,
    Flows flows,
    Timing timing,
    String scoringVersion,
    List<RepetitionQuality> repetitions,
    Autofill autofill,
    Map<String, Autofill> scores,
    Map<String, ItemCounts> itemsByCall,
    List<ConfidencePoint> confidence
) {

    public RunReport {
        repetitions = List.copyOf(repetitions);
        scores = Collections.unmodifiableMap(new LinkedHashMap<>(scores));
        itemsByCall = Collections.unmodifiableMap(new LinkedHashMap<>(itemsByCall));
        confidence = List.copyOf(confidence);
    }

    /** 칸 매핑 답을 이 확신도 이상만 넣는다고 볼 때의 결과. 모델마다 확신도의 뜻이 달라 같은 기준이 공정한지 보려는 값이다. */
    public record ConfidencePoint(double threshold, AutofillOutcome counts, Double precision, Double fillRate, Double score) {
        public static ConfidencePoint of(
            double threshold,
            AutofillOutcome counts,
            Double precision,
            Double fillRate,
            Double score
        ) {
            return new ConfidencePoint(threshold, counts, precision, fillRate, score);
        }
    }

    /** 반복 하나의 항목 단위 정확도와 단계별(TOTAL·PREPARATION·MAPPING) 점수. 계산할 수 없는 값은 빠지거나 null이다. */
    public record RepetitionQuality(int repetition, Double accuracy, Map<String, Double> scores) {

        public RepetitionQuality {
            scores = Collections.unmodifiableMap(new LinkedHashMap<>(scores));
        }

        public static RepetitionQuality of(int repetition, Double accuracy, Map<String, Double> scores) {
            return new RepetitionQuality(repetition, accuracy, scores);
        }
    }

    /** 자동기입 결과 합계와 정밀도·채움률·점수({@link AutofillOutcome}). */
    public record Autofill(AutofillOutcome counts, Double precision, Double fillRate, Double score) {

        public static Autofill of(AutofillOutcome counts) {
            return new Autofill(counts, counts.precision(), counts.fillRate(), counts.score());
        }
    }

    public record Distribution(int count, Double meanMs, Double p50Ms, Double p95Ms, Double totalMs) {
        public static Distribution of(int count, Double meanMs, Double p50Ms, Double p95Ms, Double totalMs) {
            return new Distribution(count, meanMs, p50Ms, p95Ms, totalMs);
        }
    }

    public record StagePerformance(
        int calls,
        Double failureRate,
        Double throughputPerSecond,
        Distribution productCall,
        Distribution modelAttempt,
        int failedAttempts,
        Double failedAttemptMs,
        int tokenLimitAttempts
    ) {
        public static StagePerformance of(
            int calls,
            Double failureRate,
            Double throughputPerSecond,
            Distribution productCall,
            Distribution modelAttempt,
            int failedAttempts,
            Double failedAttemptMs,
            int tokenLimitAttempts
        ) {
            return new StagePerformance(
                calls, failureRate, throughputPerSecond, productCall, modelAttempt, failedAttempts, failedAttemptMs,
                tokenLimitAttempts);
        }
    }

    public record Tokens(
        int observedAttempts,
        int unobservedAttempts,
        Long inputTotal,
        Long outputTotal,
        Double inputMean,
        Double outputMean
    ) {
        public static Tokens of(
            int observedAttempts,
            int unobservedAttempts,
            Long inputTotal,
            Long outputTotal,
            Double inputMean,
            Double outputMean
        ) {
            return new Tokens(observedAttempts, unobservedAttempts, inputTotal, outputTotal, inputMean, outputMean);
        }
    }

    /**
     * 자동기입 1번 단위 묶음({@link RunReporter} 참고). 토큰은 자동기입 1번에 쓴 관측 토큰의 평균이다.
     * {@code tokens}는 이를 시점(PREPARATION·MAPPING)과 하는 일(SECTION_CLASSIFY·INTERACTION_DECISION·GENERIC_FIELDS)로
     * 나눈 값이고, 시점끼리 또는 하는 일끼리 더하면 TOTAL이 된다.
     */
    public record Flows(
        int count,
        Double failureRate,
        Distribution time,
        Double inputTokensMean,
        Double outputTokensMean,
        Map<String, FlowTokens> tokens
    ) {

        public Flows {
            tokens = Collections.unmodifiableMap(new LinkedHashMap<>(tokens));
        }

        public static Flows of(int count, Double failureRate, Distribution time, Map<String, FlowTokens> tokens) {
            FlowTokens total = tokens.get("TOTAL");
            return new Flows(count, failureRate, time, total.input(), total.output(), tokens);
        }
    }

    /** 자동기입 1번에 쓴 평균 토큰. 관측한 시도가 하나도 없으면 null이다. */
    public record FlowTokens(Double input, Double output) {
        public static FlowTokens of(Double input, Double output) {
            return new FlowTokens(input, output);
        }
    }

    public record Timing(
        Long queueWaitMs,
        Long elapsedMs,
        Double firstRepetitionMeanMs,
        Double laterRepetitionsMeanMs
    ) {
        public static Timing of(
            Long queueWaitMs,
            Long elapsedMs,
            Double firstRepetitionMeanMs,
            Double laterRepetitionsMeanMs
        ) {
            return new Timing(queueWaitMs, elapsedMs, firstRepetitionMeanMs, laterRepetitionsMeanMs);
        }
    }
}
