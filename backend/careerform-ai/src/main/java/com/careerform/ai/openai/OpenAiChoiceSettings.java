package com.careerform.ai.openai;

import java.util.regex.Pattern;

import com.careerform.ai.policy.RetryPolicy;

/**
 * OpenAI 호환 선택 모델 설정. 값의 범위는 {@link OpenAiChoiceClient}가 만들 때 검사한다.
 *
 * @param systemPrompt 질문과 답 형식을 모델에 알리는 시스템 메시지. 무엇에 관한 질문인지는 쓰는 쪽이 정한다
 * @param minConfidence {@code choose}가 이 확신도 미만인 답을 기권으로 바꾸는 기준
 * @param rateLimitRetry 429 응답에 다시 보낼 횟수와 대기 방식
 * @param maxResponseChars 응답 본문 문자 수 상한. null이면 두지 않는다(공급자는 응답 크기를 정하지 않는다)
 */
public record OpenAiChoiceSettings(
    String systemPrompt,
    Protocol protocol,
    String model,
    double minConfidence,
    RetryPolicy rateLimitRetry,
    Integer maxResponseChars
) {

    private static final Pattern PROVIDER_NAME = Pattern.compile("^[a-z][a-z0-9-]{1,31}$");

    /** OpenAI 자체: 엄격 스키마와 추론 강도를 보낸다. */
    public static OpenAiChoiceSettings openAi(
        String systemPrompt,
        String model,
        String reasoningEffort,
        double minConfidence,
        RetryPolicy rateLimitRetry
    ) {
        if (reasoningEffort == null || reasoningEffort.isBlank()) {
            throw new IllegalStateException("Invalid OpenAI choice model configuration");
        }
        return new OpenAiChoiceSettings(systemPrompt, new Protocol("openai", ResponseFormat.JSON_SCHEMA, reasoningEffort),
            model, minConfidence, rateLimitRetry, null);
    }

    /** 같은 설정으로 모델 이름만 바꾼 사본. */
    public OpenAiChoiceSettings withModel(String nextModel) {
        return new OpenAiChoiceSettings(systemPrompt, protocol, nextModel, minConfidence, rateLimitRetry,
            maxResponseChars);
    }

    /** 응답 형식. JSON_SCHEMA는 질문별 선택지 enum 엄격 스키마, JSON_OBJECT는 형식만 JSON으로 고정한다. */
    public enum ResponseFormat {
        JSON_SCHEMA,
        JSON_OBJECT
    }

    /**
     * 공급자별 전송 규칙. {@code reasoningEffort}가 null이면 추론 옵션을 보내지 않는다.
     * {@code provider}는 결과와 측정 기록에 남는 공급자 이름이다.
     */
    public record Protocol(String provider, ResponseFormat format, String reasoningEffort) {

        public Protocol {
            if (provider == null || !PROVIDER_NAME.matcher(provider).matches() || format == null
                || (reasoningEffort != null && reasoningEffort.isBlank())) {
                throw new IllegalStateException("Invalid OpenAI-compatible protocol");
            }
        }

        public static Protocol of(String provider, ResponseFormat format, String reasoningEffort) {
            return new Protocol(provider, format, reasoningEffort);
        }
    }
}
