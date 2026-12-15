package com.careerform.ai.autoconfigure;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

import com.careerform.ai.jev.JevCallTracing;
import com.careerform.ai.jev.JevChoiceModel;
import com.careerform.ai.jev.JevClient;
import com.careerform.ai.jev.JevSettings;
import com.careerform.ai.jev.JevTransport;
import com.careerform.ai.observation.ModelCallObserver;

/**
 * JEV 클라이언트와 선택 모델 포트를 설정값으로 조립한다. {@code career-form.ai.jev.enabled=true}일 때만 켠다.
 * 호출 기록({@link ModelCallObserver})과 추적({@link JevCallTracing})은 서비스가 빈으로 내면 쓰고, 없으면 쓰지 않는다.
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "career-form.ai.jev", name = "enabled", havingValue = "true")
public class JevAutoConfiguration {

    /**
     * 클라이언트가 쓰는 설정. 추적 훅처럼 같은 값이 필요한 서비스 빈은 설정 키를 다시 읽지 않고 이 빈을 받는다.
     * {@code connect-timeout-ms}, {@code max-response-chars}는 적었을 때만 적용한다.
     */
    @Bean
    @ConditionalOnMissingBean
    public JevSettings jevSettings(
        @Value("${career-form.analysis.jev.api-key:}") String apiKey,
        @Value("${career-form.analysis.jev.model:jev-latest}") String model,
        @Value("${career-form.analysis.jev.timeout-ms:2000}") int timeoutMs,
        @Value("${career-form.analysis.jev.min-confidence:0.8}") double minConfidence,
        @Value("${career-form.analysis.jev.data-policy-reviewed:false}") boolean dataPolicyReviewed,
        @Value("${career-form.analysis.jev.connect-timeout-ms:#{null}}") Integer connectTimeoutMs,
        @Value("${career-form.analysis.jev.max-response-chars:#{null}}") Integer maxResponseChars
    ) {
        return new JevSettings(apiKey, model, timeoutMs, minConfidence, dataPolicyReviewed, connectTimeoutMs,
            maxResponseChars);
    }

    @Bean
    @ConditionalOnMissingBean
    public JevClient jevClient(
        JevSettings settings,
        ObjectProvider<ModelCallObserver> observer,
        ObjectProvider<JevCallTracing> tracing
    ) {
        return new JevClient(JevTransport.http(settings), settings,
            observer.getIfAvailable(() -> ModelCallObserver.NONE),
            tracing.getIfAvailable(() -> JevCallTracing.NONE));
    }

    @Bean
    @ConditionalOnMissingBean
    public JevChoiceModel jevChoiceModel(JevClient client) {
        return new JevChoiceModel(client);
    }
}
