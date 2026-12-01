package com.careerform.formanalysis.infrastructure.ai;

import com.careerform.formanalysis.application.port.model.ChoiceModel;
import com.careerform.formanalysis.domain.SectionCategories;
import com.careerform.formanalysis.domain.SupportedProfileFields;
import java.util.concurrent.Semaphore;

/** 테스트에서 범용 분석기를 만든다. 캐시를 넘기지 않으면 캐시 없이 만든다. */
public final class ChoiceFieldResolvers {
    private ChoiceFieldResolvers() {
    }

    public static ChoiceFieldResolver of(
        ChoiceModel client,
        SupportedProfileFields fields,
        SectionCategories categories,
        int sectionConcurrency,
        int fieldBatchSize,
        int maxConcurrent,
        long permitTimeoutMs
    ) {
        return of(client, fields, categories, sectionConcurrency, fieldBatchSize,
            ChoiceFieldResolver.permits(maxConcurrent), permitTimeoutMs);
    }

    public static ChoiceFieldResolver of(
        ChoiceModel client,
        SupportedProfileFields fields,
        SectionCategories categories,
        int sectionConcurrency,
        int fieldBatchSize,
        Semaphore permits,
        long permitTimeoutMs
    ) {
        return of(client, fields, categories, sectionConcurrency, fieldBatchSize, permits, permitTimeoutMs,
            SectionAnswerCache.disabled());
    }

    public static ChoiceFieldResolver of(
        ChoiceModel client,
        SupportedProfileFields fields,
        SectionCategories categories,
        int sectionConcurrency,
        int fieldBatchSize,
        int maxConcurrent,
        long permitTimeoutMs,
        SectionAnswerCache answerCache
    ) {
        return of(client, fields, categories, sectionConcurrency, fieldBatchSize,
            ChoiceFieldResolver.permits(maxConcurrent), permitTimeoutMs, answerCache);
    }

    public static ChoiceFieldResolver of(
        ChoiceModel client,
        SupportedProfileFields fields,
        SectionCategories categories,
        int sectionConcurrency,
        int fieldBatchSize,
        Semaphore permits,
        long permitTimeoutMs,
        SectionAnswerCache answerCache
    ) {
        return new ChoiceFieldResolver(client, fields, categories, sectionConcurrency, fieldBatchSize, permits,
            permitTimeoutMs, answerCache);
    }
}
