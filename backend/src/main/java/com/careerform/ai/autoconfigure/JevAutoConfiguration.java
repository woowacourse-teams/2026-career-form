package com.careerform.ai.autoconfigure;

import java.time.Duration;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.convert.DurationStyle;
import org.springframework.context.annotation.Bean;

import com.careerform.ai.jev.JevCallTracing;
import com.careerform.ai.jev.JevChoiceModel;
import com.careerform.ai.jev.JevClient;
import com.careerform.ai.jev.JevSettings;
import com.careerform.ai.jev.JevTransport;
import com.careerform.ai.observation.ModelCallObserver;
import com.careerform.ai.policy.RetryPolicy;

/**
 * JEV 클라이언트와 선택 모델 포트를 설정값으로 조립한다. {@code career-form.ai.jev.enabled=true}일 때만 켠다.
 * 호출 기록({@link ModelCallObserver})과 추적({@link JevCallTracing})은 서비스가 빈으로 내면 쓰고, 없으면 쓰지 않는다.
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "career-form.ai.jev", name = "enabled", havingValue = "true")
public class JevAutoConfiguration {

    /** 서비스가 이 이름의 {@link RetryPolicy} 빈을 내면 429 재시도에 그 정책을 쓴다. */
    public static final String RATE_LIMIT_RETRY = "jevRateLimitRetry";

    /**
     * 429 재시도 정책. 서비스가 같은 이름의 빈을 내면 물러난다.
     * {@code rate-limit-strategy}로 방식을 고른다: {@code fixed}, {@code linear}, {@code exponential}(기본),
     * {@code exponential-jitter}. 횟수는 {@code rate-limit-retries}, 첫 대기(또는 증가량)는 {@code rate-limit-backoff},
     * 지터의 상한은 {@code rate-limit-max-backoff}(적었을 때만)다. {@code honor-retry-after=true}면 서버의
     * {@code Retry-After}를 먼저 따른다.
     */
    @Bean(RATE_LIMIT_RETRY)
    @ConditionalOnMissingBean(name = RATE_LIMIT_RETRY)
    public RetryPolicy jevRateLimitRetry(
        @Value("${career-form.analysis.jev.rate-limit-strategy:exponential}") String strategy,
        @Value("${career-form.analysis.jev.rate-limit-retries:2}") int retries,
        @Value("${career-form.analysis.jev.rate-limit-backoff:500ms}") String backoff,
        @Value("${career-form.analysis.jev.rate-limit-max-backoff:}") String maxBackoff,
        @Value("${career-form.analysis.jev.honor-retry-after:false}") boolean honorRetryAfter
    ) {
        Duration delay = DurationStyle.detectAndParse(backoff);
        RetryPolicy policy = switch (strategy) {
            case "fixed" -> RetryPolicy.fixed(retries, delay);
            case "linear" -> RetryPolicy.linear(retries, delay);
            case "exponential" -> RetryPolicy.exponential(retries, delay);
            case "exponential-jitter" -> RetryPolicy.exponentialJitter(retries, delay,
                maxBackoff.isBlank() ? null : DurationStyle.detectAndParse(maxBackoff));
            default -> throw new IllegalStateException("Unknown JEV rate limit strategy: " + strategy);
        };
        return honorRetryAfter ? RetryPolicy.honorRetryAfter(policy) : policy;
    }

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
        @Value("${career-form.analysis.jev.max-response-chars:#{null}}") Integer maxResponseChars,
        @Qualifier(RATE_LIMIT_RETRY) RetryPolicy rateLimitRetry
    ) {
        return new JevSettings(apiKey, model, timeoutMs, minConfidence, dataPolicyReviewed, rateLimitRetry,
            connectTimeoutMs, maxResponseChars);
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
