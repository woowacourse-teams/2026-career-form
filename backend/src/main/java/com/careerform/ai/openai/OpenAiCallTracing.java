package com.careerform.ai.openai;

import org.springframework.ai.chat.model.ChatResponse;

/**
 * OpenAI 구조화 출력 호출을 추적에 남기는 훅. 무엇을 남겨도 되는지는 질문을 만든 쪽이 알기 때문에 앱이 구현한다.
 * 클라이언트는 요청을 보내기 전에 시작하고, 성공·실패와 상관없이 한 번 끝낸다.
 * 구현은 예외를 던지지 않아야 한다. 추적 실패가 호출 실패가 되면 안 된다.
 */
public interface OpenAiCallTracing {

    OpenAiCallTracing NONE = (stage, systemPrompt, input, outputType, sanitizedJson) -> Trace.NONE;

    /** 호출을 시작한다. {@code sanitizedJson}은 실제로 보내는 user 메시지 본문이다. */
    Trace begin(String stage, String systemPrompt, Object input, Class<?> outputType, String sanitizedJson);

    /** 시작한 추적 하나. */
    interface Trace {

        Trace NONE = new Trace() {
        };

        /**
         * 호출이 끝났다. 응답을 받지 못했으면 response는 null이다.
         * {@code failureDiagnostic}은 실패 원인을 닫힌 어휘로 분류한 이름이고, 성공이면 null이다.
         */
        default void complete(
            ChatResponse response,
            RuntimeException failure,
            String failureDiagnostic,
            Integer httpStatus
        ) {
        }
    }
}
