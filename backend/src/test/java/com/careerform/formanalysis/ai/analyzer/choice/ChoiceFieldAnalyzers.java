package com.careerform.formanalysis.ai.analyzer.choice;

import com.careerform.ai.model.ChoiceModel;
import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.common.domain.SectionCategories;

/** 테스트에서 범용 분석기를 만든다. 캐시를 넘기지 않으면 캐시 없이 만든다. */
public final class ChoiceFieldAnalyzers {
    private ChoiceFieldAnalyzers() {
    }

    public static ChoiceFieldAnalyzer of(
        ChoiceModel client,
        ProfileFields fields,
        SectionCategories categories,
        int sectionConcurrency,
        int fieldBatchSize
    ) {
        return of(client, fields, categories, sectionConcurrency, fieldBatchSize, ChoiceAnswerCache.disabled());
    }

    public static ChoiceFieldAnalyzer of(
        ChoiceModel client,
        ProfileFields fields,
        SectionCategories categories,
        int sectionConcurrency,
        int fieldBatchSize,
        ChoiceAnswerCache answerCache
    ) {
        return new ChoiceFieldAnalyzer(client, categories, fields, sectionConcurrency, fieldBatchSize, answerCache,
            TimeBudget.unlimited());
    }
}
