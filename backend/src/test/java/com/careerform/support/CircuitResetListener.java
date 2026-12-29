package com.careerform.support;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.springframework.test.context.TestContext;
import org.springframework.test.context.TestExecutionListener;

/**
 * 스프링 컨텍스트를 쓰는 테스트마다 시작 전에 서킷을 닫는다. 컨텍스트가 테스트 사이에 재사용되므로,
 * 앞 테스트가 공급자 실패를 일부러 만들면 서킷이 열린 채 다음 테스트로 넘어가 요청이 나가지 않는다.
 */
public final class CircuitResetListener implements TestExecutionListener {

    @Override
    public void beforeTestMethod(TestContext testContext) {
        testContext.getApplicationContext().getBeanProvider(CircuitBreakerRegistry.class)
            .ifAvailable(registry -> registry.getAllCircuitBreakers().forEach(CircuitBreaker::reset));
    }
}
