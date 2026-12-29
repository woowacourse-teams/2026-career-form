package com.careerform.ai.openai;

import java.time.Duration;

/**
 * 사용자가 응답을 기다리는 상호작용 호출의 시간 예산. 공급자가 정한 값이 아니라 쓰는 쪽이 정한다.
 *
 * @param timeout 응답 대기 시간
 * @param maxRetries SDK가 다시 보낼 최대 횟수
 */
public record OpenAiInteractionBudget(Duration timeout, int maxRetries) {

    public OpenAiInteractionBudget {
        if (timeout == null || timeout.isZero() || timeout.isNegative() || maxRetries < 0) {
            throw new IllegalStateException("Invalid OpenAI interaction budget");
        }
    }
}
