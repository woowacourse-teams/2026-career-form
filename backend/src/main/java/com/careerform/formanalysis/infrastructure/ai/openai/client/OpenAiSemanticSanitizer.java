package com.careerform.formanalysis.infrastructure.ai.openai.client;

import java.util.List;

import com.careerform.formanalysis.api.dto.request.FieldsAnalysisRequest;
import com.careerform.formanalysis.api.dto.request.PreparationAnalysisRequest;

/** Compatibility facade for existing OpenAI input records. */
public final class OpenAiSemanticSanitizer {
    private OpenAiSemanticSanitizer() {}

    public static String sanitize(String value) {
        return com.careerform.formanalysis.domain.masking.ProviderSemanticSanitizer.sanitize(value);
    }

    public static List<SafeLabel> sanitizeFields(List<FieldsAnalysisRequest.SemanticLabel> labels) {
        List<com.careerform.formanalysis.domain.masking.ProviderSemanticSanitizer.SafeLabel> safe =
            com.careerform.formanalysis.domain.masking.ProviderSemanticSanitizer.sanitizeFields(labels);
        return safe == null ? null : safe.stream().map(label -> new SafeLabel(label.source(), label.text())).toList();
    }

    public static List<SafeLabel> sanitizeActions(List<PreparationAnalysisRequest.SemanticLabel> labels) {
        List<com.careerform.formanalysis.domain.masking.ProviderSemanticSanitizer.SafeLabel> safe =
            com.careerform.formanalysis.domain.masking.ProviderSemanticSanitizer.sanitizeActions(labels);
        return safe == null ? null : safe.stream().map(label -> new SafeLabel(label.source(), label.text())).toList();
    }

    public record SafeLabel(String source, String text) {
        public static SafeLabel of(String source, String text) {
            return new SafeLabel(source, text);
        }
    }
}
