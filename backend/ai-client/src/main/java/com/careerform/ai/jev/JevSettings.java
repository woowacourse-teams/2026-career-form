package com.careerform.ai.jev;

/**
 * JEV 연결 설정. 값의 범위는 {@link JevClient}가 만들 때 검사한다.
 *
 * @param minConfidence {@code choose}가 이 확신도 미만인 답을 기권으로 바꾸는 기준
 * @param dataPolicyReviewed 공급자 데이터 정책을 검토했는지. false면 요청을 보내지 않는다
 * @param rateLimitRetries {@code answer}가 429 응답에 다시 보내는 횟수
 */
public record JevSettings(
    String apiKey,
    String model,
    int timeoutMs,
    double minConfidence,
    boolean dataPolicyReviewed,
    int rateLimitRetries
) {
}
