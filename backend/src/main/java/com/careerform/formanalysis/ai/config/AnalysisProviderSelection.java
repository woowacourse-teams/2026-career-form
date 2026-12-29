package com.careerform.formanalysis.ai.config;

import java.util.Locale;
import java.util.regex.Pattern;

import org.springframework.core.env.Environment;

/**
 * 분석마다 어느 모델 이름을 쓸지. 이름은 모델 묶음({@code AnalysisProvider})의 provider()와 같아야 한다.
 * 이름 형식만 여기서 검사하고, 그 이름의 모델이 실제로 있는지는 분석기를 조립할 때 등록부에서 확인한다.
 */
public record AnalysisProviderSelection(
    boolean enabled,
    String provider,
    String searchProvider,
    String calendarProvider,
    String sectionProvider,
    String fieldProvider
) {

    /** 섹션 분류와 범용 칸 분석의 기본 모델. 지금 이 둘을 제공하는 모델은 JEV뿐이다. */
    public static final String DEFAULT_GENERIC_PROVIDER = "jev";

    private static final Pattern NAME = Pattern.compile("^[a-z][a-z0-9-]{1,31}$");

    public AnalysisProviderSelection(boolean enabled, String provider, String searchProvider, String calendarProvider) {
        this(enabled, provider, searchProvider, calendarProvider, DEFAULT_GENERIC_PROVIDER, DEFAULT_GENERIC_PROVIDER);
    }

    public AnalysisProviderSelection(boolean enabled, String provider) {
        this(enabled, provider, provider, provider);
    }

    public AnalysisProviderSelection(boolean enabled, String provider, String searchProvider) {
        this(enabled, provider, searchProvider, provider);
    }

    /** 설정과 무관하게 분석을 켠 채 서비스를 직접 만드는 평가와 테스트용. */
    public static AnalysisProviderSelection alwaysEnabled() {
        return new AnalysisProviderSelection(true, "openai");
    }

    /** 버튼·선택지 결정에 이 모델 이름을 쓰는지. 모델 클라이언트 빈을 만들지 정할 때 쓴다. */
    public boolean uses(String name) {
        return enabled && (provider.equals(name) || searchProvider.equals(name) || calendarProvider.equals(name));
    }

    public boolean splitInteractions() {
        return !provider.equals(searchProvider) || !provider.equals(calendarProvider);
    }

    public static AnalysisProviderSelection from(Environment environment) {
        Boolean modern = flag(environment.getProperty("career-form.analysis.enabled"));
        Boolean legacy = flag(environment.getProperty("career-form.llm.enabled"));
        if (modern != null && legacy != null && !modern.equals(legacy))
            throw new IllegalStateException("Conflicting analysis enable settings");
        boolean enabled = modern != null ? modern : Boolean.TRUE.equals(legacy);
        String provider = name(environment, "career-form.analysis.provider", "jev", "Unsupported analysis provider");
        String search = name(environment, "career-form.analysis.search-provider", provider, "Unsupported search provider");
        String calendar =
            name(environment, "career-form.analysis.calendar-provider", provider, "Unsupported calendar provider");
        String section = name(environment, "career-form.analysis.section-provider", DEFAULT_GENERIC_PROVIDER,
            "Unsupported section provider");
        String field = name(environment, "career-form.analysis.field-provider", DEFAULT_GENERIC_PROVIDER,
            "Unsupported field provider");
        return new AnalysisProviderSelection(enabled, provider, search, calendar, section, field);
    }

    private static String name(Environment environment, String key, String fallback, String message) {
        String value = environment.getProperty(key, "").trim().toLowerCase(Locale.ROOT);
        if (value.isEmpty()) {
            value = fallback;
        }
        if (!NAME.matcher(value).matches()) {
            throw new IllegalStateException(message);
        }
        return value;
    }

    private static Boolean flag(String value) {
        if (value == null || value.isBlank()) return null;
        if ("true".equalsIgnoreCase(value)) return true;
        if ("false".equalsIgnoreCase(value)) return false;
        throw new IllegalStateException("Analysis enabled must be true or false");
    }
}
