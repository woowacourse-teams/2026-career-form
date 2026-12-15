package com.careerform.formanalysis.ai.provider.jev;

import java.util.Optional;

import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Component;

import com.careerform.formanalysis.ai.analyzer.choice.ChoiceFieldAnalyzer;
import com.careerform.formanalysis.ai.analyzer.choice.ChoiceFieldSettings;
import com.careerform.formanalysis.ai.analyzer.choice.ChoiceInteractionAnalyzer;
import com.careerform.formanalysis.ai.analyzer.choice.ChoiceSectionAnalyzer;
import com.careerform.ai.model.ChoiceModel;
import com.careerform.formanalysis.ai.analyzer.choice.ChoiceAnswerCache;
import com.careerform.ai.policy.ConcurrencyLimitedChoiceModel;
import com.careerform.formanalysis.ai.config.AnalysisProviderConditions.UsesJev;
import com.careerform.formanalysis.ai.provider.AnalysisProvider;
import com.careerform.ai.jev.JevChoiceModel;
import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.common.domain.SectionCategories;
import com.careerform.formanalysis.generic.field.application.port.FieldAnalyzer;
import com.careerform.formanalysis.generic.interaction.application.port.InteractionAnalyzer;
import com.careerform.formanalysis.generic.section.application.port.SectionAnalyzer;

/** JEV가 제공하는 분석 묶음. 세 분석 모두 공급자 무관 질문 구성에 JEV 선택 모델을 끼운다. */
@Component
@Conditional(UsesJev.class)
public final class JevAnalysisProvider implements AnalysisProvider {

    private final String provider;
    private final SectionAnalyzer section;
    private final FieldAnalyzer field;
    private final InteractionAnalyzer interaction;

    public JevAnalysisProvider(
        JevChoiceModel model,
        ProfileFields fields,
        SectionCategories categories,
        ChoiceFieldSettings settings,
        ChoiceAnswerCache answerCache
    ) {
        this.provider = model.provider();
        this.section = new ChoiceSectionAnalyzer(model, categories);
        ChoiceModel limited = new ConcurrencyLimitedChoiceModel(model, settings.permits(), settings.permitTimeoutMs());
        this.field = new ChoiceFieldAnalyzer(limited, categories, fields, settings.sectionConcurrency(),
            settings.fieldBatchSize(), answerCache);
        this.interaction = new ChoiceInteractionAnalyzer(model);
    }

    @Override
    public String provider() {
        return provider;
    }

    @Override
    public Optional<SectionAnalyzer> section() {
        return Optional.of(section);
    }

    @Override
    public Optional<FieldAnalyzer> field() {
        return Optional.of(field);
    }

    @Override
    public Optional<InteractionAnalyzer> interaction() {
        return Optional.of(interaction);
    }
}
