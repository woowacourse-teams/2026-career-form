package com.careerform.formanalysis.ai.provider;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.careerform.formanalysis.generic.field.application.port.FieldAnalyzer;
import com.careerform.formanalysis.generic.interaction.application.port.InteractionAnalyzer;
import com.careerform.formanalysis.generic.section.application.port.SectionAnalyzer;

/** 공급자 이름으로 분석 구현을 찾는 등록부. 이름이 겹치면 시작하지 않는다. */
public final class AnalysisProviderRegistry {

    private final Map<String, AnalysisProvider> providers = new LinkedHashMap<>();

    public AnalysisProviderRegistry(List<? extends AnalysisProvider> providers) {
        for (AnalysisProvider provider : providers) {
            if (this.providers.putIfAbsent(provider.provider(), provider) != null) {
                throw new IllegalStateException("Duplicate analysis provider: " + provider.provider());
            }
        }
    }

    public Set<String> providers() {
        return Set.copyOf(providers.keySet());
    }

    public Optional<SectionAnalyzer> section(String provider) {
        return find(provider).flatMap(AnalysisProvider::section);
    }

    public Optional<FieldAnalyzer> field(String provider) {
        return find(provider).flatMap(AnalysisProvider::field);
    }

    public Optional<InteractionAnalyzer> interaction(String provider) {
        return find(provider).flatMap(AnalysisProvider::interaction);
    }

    private Optional<AnalysisProvider> find(String provider) {
        return Optional.ofNullable(providers.get(provider));
    }
}
