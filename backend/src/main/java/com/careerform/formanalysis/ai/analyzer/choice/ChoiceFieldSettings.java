package com.careerform.formanalysis.ai.analyzer.choice;

import java.util.concurrent.Semaphore;

/**
 * 범용 칸 분석의 배치와 서버 전체 동시 호출 상한. 운영 분석기와 평가 사본이 같은 {@code permits}를 나눠 쓴다.
 */
public record ChoiceFieldSettings(int sectionConcurrency, int fieldBatchSize, Semaphore permits, long permitTimeoutMs) {
}
