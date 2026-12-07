package com.careerform.formanalysis.ai.analyzer.choice;

import java.util.concurrent.Semaphore;

import com.careerform.ai.model.ChoiceModel;
import com.careerform.ai.policy.ChoiceAnswerCache;
import com.careerform.ai.policy.ConcurrencyLimitedChoiceModel;
import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.common.domain.SectionCategories;

/**
 * 테스트에서 범용 분석기를 운영과 같은 모양(모델을 서버 전체 동시 호출 상한으로 감쌈)으로 만든다.
 * 캐시를 넘기지 않으면 캐시 없이 만든다.
 */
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
            ConcurrencyLimitedChoiceModel.permits(maxConcurrent), permitTimeoutMs);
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
            ChoiceAnswerCache.disabled());
    }

    public static ChoiceFieldAnalyzer of(
        ChoiceModel client,
        ProfileFields fields,
        SectionCategories categories,
        int sectionConcurrency,
        int fieldBatchSize,
        int maxConcurrent,
        long permitTimeoutMs,
        ChoiceAnswerCache answerCache
    ) {
        return of(client, fields, categories, sectionConcurrency, fieldBatchSize,
            ConcurrencyLimitedChoiceModel.permits(maxConcurrent), permitTimeoutMs, answerCache);
    }

    public static ChoiceFieldAnalyzer of(
        ChoiceModel client,
        ProfileFields fields,
        SectionCategories categories,
        int sectionConcurrency,
        int fieldBatchSize,
        Semaphore permits,
        long permitTimeoutMs,
        ChoiceAnswerCache answerCache
    ) {
        ChoiceModel limited = new ConcurrencyLimitedChoiceModel(client, permits, permitTimeoutMs);
        return new ChoiceFieldAnalyzer(limited, categories, fields, sectionConcurrency, fieldBatchSize, answerCache);
    }
}
