package com.careerform.formanalysis.ai.analyzer.choice;

/**
 * 범용 분석 설정. 칸 분석의 섹션 병렬 수와 배치 크기, 요청별 전체 시한을 담는다.
 * 섹션 병렬 수가 0이면 칸을 하나도 분석하지 않고, 배치 크기가 0이면 배치 반복이 끝나지 않으므로 만들 때 거부한다.
 *
 * @param sectionTimeBudget 섹션 분류 요청의 전체 시한. 넘기면 분석 실패로 돌린다
 * @param interactionTimeBudget 버튼·선택 결정 요청의 전체 시한. 넘기면 분석 실패로 돌린다
 * @param fieldsTimeBudget 칸 매핑 요청의 전체 시한. 넘기면 끝난 섹션만 돌려준다
 */
public record ChoiceAnalysisSettings(
    int sectionConcurrency,
    int fieldBatchSize,
    TimeBudget sectionTimeBudget,
    TimeBudget interactionTimeBudget,
    TimeBudget fieldsTimeBudget
) {

    public ChoiceAnalysisSettings {
        if (sectionConcurrency < 1 || fieldBatchSize < 1 || fieldBatchSize > 128) {
            throw new IllegalStateException("Invalid generic field analysis configuration");
        }
    }
}
