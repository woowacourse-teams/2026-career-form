package com.careerform.formanalysis.ai.analyzer.choice;

import java.util.concurrent.Semaphore;

/**
 * 범용 칸 분석의 배치와 서버 전체 동시 호출 상한. 운영 분석기와 평가 사본이 같은 {@code permits}를 나눠 쓴다.
 * 섹션 병렬 수가 0이면 칸을 하나도 분석하지 않고, 배치 크기가 0이면 배치 반복이 끝나지 않으므로 만들 때 거부한다.
 */
public record ChoiceFieldSettings(int sectionConcurrency, int fieldBatchSize, Semaphore permits, long permitTimeoutMs) {

    public ChoiceFieldSettings {
        if (sectionConcurrency < 1 || fieldBatchSize < 1 || fieldBatchSize > 128 || permitTimeoutMs < 0) {
            throw new IllegalStateException("Invalid generic field analysis configuration");
        }
    }
}
