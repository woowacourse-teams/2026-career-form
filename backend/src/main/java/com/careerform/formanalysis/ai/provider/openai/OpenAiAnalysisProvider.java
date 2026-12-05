package com.careerform.formanalysis.ai.provider.openai;

import java.util.Optional;

import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Component;

import com.careerform.formanalysis.ai.analyzer.structured.StructuredInteractionAnalyzer;
import com.careerform.formanalysis.ai.config.AnalysisProviderConditions.UsesOpenAi;
import com.careerform.formanalysis.ai.provider.AnalysisProvider;
import com.careerform.formanalysis.ai.provider.openai.client.OpenAiClient;
import com.careerform.formanalysis.generic.interaction.application.port.InteractionAnalyzer;

/** OpenAI가 제공하는 분석 묶음. 지금은 버튼·선택지 결정만 제공한다. */
@Component
@Conditional(UsesOpenAi.class)
public final class OpenAiAnalysisProvider implements AnalysisProvider {

    public static final String PROVIDER = "openai";

    private final InteractionAnalyzer interaction;

    public OpenAiAnalysisProvider(OpenAiClient client) {
        this.interaction = new StructuredInteractionAnalyzer(client);
    }

    @Override
    public String provider() {
        return PROVIDER;
    }

    @Override
    public Optional<InteractionAnalyzer> interaction() {
        return Optional.of(interaction);
    }
}
