package com.careerform.formanalysis.ai.analyzer.choice;

import com.careerform.formanalysis.ai.analyzer.choice.ChoiceFieldAnalyzer;
import com.careerform.formanalysis.ai.analyzer.choice.SectionAnswerCache;
import com.careerform.formanalysis.ai.model.ChoiceModel;
import com.careerform.formanalysis.common.domain.SectionCategories;
import com.careerform.formanalysis.common.domain.ProfileFields;
import java.util.concurrent.Semaphore;

/** 테스트에서 범용 분석기를 만든다. 캐시를 넘기지 않으면 캐시 없이 만든다. */
public final class ChoiceFieldAnalyzers {
    private ChoiceFieldAnalyzers() {
    }

    public static ChoiceFieldAnalyzer of(
        ChoiceModel client,
        ProfileFields fields,
        SectionCategories categories,
        int sectionConcurrency,
        int fieldBatchSize,
        int maxConcurrent,
        long permitTimeoutMs
    ) {
        return of(client, fields, categories, sectionConcurrency, fieldBatchSize,
            ChoiceFieldAnalyzer.permits(maxConcurrent), permitTimeoutMs);
    }

    public static ChoiceFieldAnalyzer of(
        ChoiceModel client,
        ProfileFields fields,
        SectionCategories categories,
        int sectionConcurrency,
        int fieldBatchSize,
        Semaphore permits,
        long permitTimeoutMs
    ) {
        return of(client, fields, categories, sectionConcurrency, fieldBatchSize, permits, permitTimeoutMs,
            SectionAnswerCache.disabled());
    }

    public static ChoiceFieldAnalyzer of(
        ChoiceModel client,
        ProfileFields fields,
        SectionCategories categories,
        int sectionConcurrency,
        int fieldBatchSize,
        int maxConcurrent,
        long permitTimeoutMs,
        SectionAnswerCache answerCache
    ) {
        return of(client, fields, categories, sectionConcurrency, fieldBatchSize,
            ChoiceFieldAnalyzer.permits(maxConcurrent), permitTimeoutMs, answerCache);
    }

    public static ChoiceFieldAnalyzer of(
        ChoiceModel client,
        ProfileFields fields,
        SectionCategories categories,
        int sectionConcurrency,
        int fieldBatchSize,
        Semaphore permits,
        long permitTimeoutMs,
        SectionAnswerCache answerCache
    ) {
        return new ChoiceFieldAnalyzer(client, fields, categories, sectionConcurrency, fieldBatchSize, permits,
            permitTimeoutMs, answerCache);
    }
}
