package com.careerform.formanalysis.ai.analyzer.choice;

/**
 * 범용 칸 분석의 섹션 병렬 수와 배치 크기.
 * 섹션 병렬 수가 0이면 칸을 하나도 분석하지 않고, 배치 크기가 0이면 배치 반복이 끝나지 않으므로 만들 때 거부한다.
 */
public record ChoiceFieldSettings(int sectionConcurrency, int fieldBatchSize) {

    public ChoiceFieldSettings {
        if (sectionConcurrency < 1 || fieldBatchSize < 1 || fieldBatchSize > 128) {
            throw new IllegalStateException("Invalid generic field analysis configuration");
        }
    }
}
