package com.careerform.formanalysis.infrastructure.adapter.openai;

import java.util.List;

import com.careerform.formanalysis.dto.FieldsAnalysisRequest;
import com.careerform.formanalysis.dto.PreparationAnalysisRequest;

/** Compatibility facade for existing OpenAI input records. */
final class ProviderSemanticSanitizer {
    private ProviderSemanticSanitizer() {}

    static String sanitize(String value) {
        return com.careerform.formanalysis.infrastructure.adapter.ProviderSemanticSanitizer.sanitize(value);
    }

    static List<SafeLabel> sanitizeFields(List<FieldsAnalysisRequest.SemanticLabel> labels) {
        var safe = com.careerform.formanalysis.infrastructure.adapter.ProviderSemanticSanitizer.sanitizeFields(labels);
        return safe == null ? null : safe.stream().map(label -> new SafeLabel(label.source(), label.text())).toList();
    }

    static List<SafeLabel> sanitizeActions(List<PreparationAnalysisRequest.SemanticLabel> labels) {
        var safe = com.careerform.formanalysis.infrastructure.adapter.ProviderSemanticSanitizer.sanitizeActions(labels);
        return safe == null ? null : safe.stream().map(label -> new SafeLabel(label.source(), label.text())).toList();
    }

    record SafeLabel(String source, String text) {
        static SafeLabel of(String source, String text) {
            return new SafeLabel(source, text);
        }
    }
}
