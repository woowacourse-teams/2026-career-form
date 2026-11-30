package com.careerform.formanalysis.client.openai;

import java.util.List;

import com.careerform.formanalysis.dto.FieldsAnalysisRequest;
import com.careerform.formanalysis.dto.PreparationAnalysisRequest;

/** Compatibility facade for existing OpenAI input records. */
public final class ProviderSemanticSanitizer {
    private ProviderSemanticSanitizer() {}

    public static String sanitize(String value) {
        return com.careerform.formanalysis.client.ProviderSemanticSanitizer.sanitize(value);
    }

    public static List<SafeLabel> sanitizeFields(List<FieldsAnalysisRequest.SemanticLabel> labels) {
        var safe = com.careerform.formanalysis.client.ProviderSemanticSanitizer.sanitizeFields(labels);
        return safe == null ? null : safe.stream().map(label -> new SafeLabel(label.source(), label.text())).toList();
    }

    public static List<SafeLabel> sanitizeActions(List<PreparationAnalysisRequest.SemanticLabel> labels) {
        var safe = com.careerform.formanalysis.client.ProviderSemanticSanitizer.sanitizeActions(labels);
        return safe == null ? null : safe.stream().map(label -> new SafeLabel(label.source(), label.text())).toList();
    }

    public record SafeLabel(String source, String text) {
        static SafeLabel of(String source, String text) {
            return new SafeLabel(source, text);
        }
    }
}
