package com.careerform.ai.perplexity;

import com.careerform.ai.policy.RetryPolicy;

/**
 * Perplexity Decider 설정. 값의 범위는 {@link DeciderClient}가 만들 때 검사한다.
 *
 * @param model 모델 이름. {@code latest} 별칭은 가리키는 모델이 바뀌므로 버전을 적은 이름을 쓴다
 * @param minConfidence {@code choose}가 이 확신도 미만인 답을 보류로 바꾸는 기준
 * @param rateLimitRetry 429 응답에 다시 보낼 횟수와 대기 방식
 */
public record DeciderSettings(String model, double minConfidence, RetryPolicy rateLimitRetry) {

    /** 같은 설정으로 모델 이름만 바꾼 사본. */
    public DeciderSettings withModel(String nextModel) {
        return new DeciderSettings(nextModel, minConfidence, rateLimitRetry);
    }
}
