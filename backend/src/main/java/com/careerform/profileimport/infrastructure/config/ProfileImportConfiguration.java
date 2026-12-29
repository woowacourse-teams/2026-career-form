package com.careerform.profileimport.infrastructure.config;

import java.net.URI;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

import com.careerform.ai.openai.OpenAiChoiceModel;
import com.careerform.ai.openai.OpenAiTransport;
import com.careerform.monitoring.ExternalCallMetrics;
import com.careerform.monitoring.tracing.LangSmithTraceRecorder;
import com.careerform.profileimport.application.service.ProfileImportService;
import com.careerform.profileimport.domain.ProfileDraftSchema;
import com.careerform.profileimport.infrastructure.client.ResumeExtractionModel;

/**
 * 폼 분석 공급자 선택(career-form.analysis.*)과 무관하게 OpenAI 키가 있으면 켜진다. 키가 없으면 API는
 * PROFILE_IMPORT_NOT_CONFIGURED를 돌려준다. 키와 모델은 기존 OPENAI_API_KEY, CAREER_FORM_LLM_MODEL을 쓴다.
 * 값 트레이스(career-form.profile-import.trace-values)는 기본 끔이고 application-local.yml,
 * application-staging.yml에서만 켠다. prod 프로필이 활성이면 설정 값과 관계없이 끈다.
 */
@Configuration(proxyBeanMethods = false)
public class ProfileImportConfiguration {
    public static final String PRODUCTION_PROFILE = "prod";

    @Bean
    public ProfileImportService profileImportService(
        @Value("${career-form.profile-import.openai.api-key:}") String apiKey,
        @Value("${career-form.profile-import.openai.endpoint:https://api.openai.com/v1/chat/completions}") URI endpoint,
        @Value("${career-form.profile-import.openai.model:gpt-5.6-luna}") String model,
        @Value("${career-form.profile-import.openai.reasoning-effort:none}") String reasoningEffort,
        @Value("${career-form.profile-import.openai.timeout-ms:60000}") int timeoutMs,
        @Value("${career-form.profile-import.openai.max-output-tokens:8192}") int maxOutputTokens,
        @Value("${career-form.profile-import.max-chars:20000}") int maxChars,
        @Value("${career-form.profile-import.trace-values:false}") boolean traceValues,
        Environment environment,
        ObjectProvider<ExternalCallMetrics> metrics,
        ObjectProvider<LangSmithTraceRecorder> traces
    ) {
        ProfileDraftSchema schema = new ProfileDraftSchema();
        ResumeExtractionModel extraction = apiKey == null || apiKey.isBlank() ? null : new ResumeExtractionModel(
            OpenAiTransport.http(endpoint, apiKey, timeoutMs), model, reasoningEffort, maxOutputTokens, schema);
        return new ProfileImportService(extraction, schema, maxChars, model, metrics.getIfAvailable(),
            traces.getIfAvailable(), traceValues && !environment.acceptsProfiles(Profiles.of(PRODUCTION_PROFILE)));
    }
}
