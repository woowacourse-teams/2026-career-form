package com.careerform.ai.jev;

/**
 * JEV 연결 설정. 공급자가 공식으로 정하지 않은 한도는 모두 여기서 받는다.
 * 값의 범위는 {@link JevClient}가 만들 때 검사한다.
 *
 * @param timeoutMs 응답 대기 시간. 상한은 두지 않는다
 * @param minConfidence {@code choose}가 이 확신도 미만인 답을 기권으로 바꾸는 기준
 * @param dataPolicyReviewed 공급자 데이터 정책을 검토했는지. false면 요청을 보내지 않는다
 * @param connectTimeoutMs 연결 대기 시간. null이면 따로 두지 않고 응답 대기 시간만 적용한다
 * @param maxResponseChars 응답 본문 문자 수 상한. null이면 두지 않는다(공급자는 응답 크기를 정하지 않는다)
 */
public record JevSettings(
    String apiKey,
    String model,
    int timeoutMs,
    double minConfidence,
    boolean dataPolicyReviewed,
    Integer connectTimeoutMs,
    Integer maxResponseChars
) {
}
