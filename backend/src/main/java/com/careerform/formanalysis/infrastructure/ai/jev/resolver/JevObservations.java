package com.careerform.formanalysis.infrastructure.ai.jev.resolver;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.careerform.formanalysis.api.dto.request.FieldsAnalysisRequest.FieldCandidate;
import com.careerform.formanalysis.api.dto.request.FieldsAnalysisRequest.SemanticContext;
import com.careerform.formanalysis.api.dto.request.PreparationAnalysisRequest.ActionCandidate;
import com.careerform.formanalysis.domain.masking.ProviderSemanticSanitizer;
import com.careerform.formanalysis.domain.masking.ProviderSemanticSanitizer.SafeLabel;

public final class JevObservations {

    private JevObservations() {
    }

    public static Map<String, Object> field(String section, int row, FieldCandidate field) {
        Map<String, Object> result = identity(section, row, field.displayName());
        text(result, "placeholder", field.placeholder());
        state(result, field.element(), field.control(), field.visibility(),
            field.disabled(), field.readonly(), field.inert());
        if (field.semanticContext() != null) {
            context(result, field.semanticContext());
        }
        if (field.options() != null) {
            result.put("options", field.options().stream()
                .map(option -> ProviderSemanticSanitizer.sanitize(option.displayName()))
                .filter(Objects::nonNull)
                .toList());
        }
        return result;
    }

    public static Map<String, Object> action(String section, int row, ActionCandidate action) {
        Map<String, Object> result = identity(section, row, action.displayName());
        state(result, action.element(), action.control(), action.visibility(),
            action.disabled(), action.readonly(), action.inert());
        if (action.semanticContext() != null) {
            labels(result, ProviderSemanticSanitizer.sanitizeActions(action.semanticContext().labels()));
        }
        return result;
    }

    private static Map<String, Object> identity(String section, int row, String label) {
        Map<String, Object> result = new LinkedHashMap<>();
        text(result, "section", section);
        result.put("rowIndex", row);
        text(result, "label", label);
        return result;
    }

    private static void state(
        Map<String, Object> result,
        Object element,
        Object control,
        Object visibility,
        Boolean disabled,
        Boolean readonly,
        Boolean inert
    ) {
        result.put("element", element);
        result.put("control", control);
        result.put("visibility", visibility);
        result.put("disabled", Boolean.TRUE.equals(disabled));
        result.put("readonly", Boolean.TRUE.equals(readonly));
        result.put("inert", Boolean.TRUE.equals(inert));
    }

    private static void context(Map<String, Object> result, SemanticContext context) {
        labels(result, ProviderSemanticSanitizer.sanitizeFields(context.labels()));
        if (context.inputType() != null) {
            result.put("inputType", context.inputType());
        }
        if (context.autocomplete() != null) {
            result.put("autocomplete", context.autocomplete());
        }
        if (context.repeat() != null) {
            result.put("repeat", Map.of(
                "rowIndex", context.repeat().rowIndex(), "rowCount", context.repeat().rowCount()));
        }
    }

    private static void labels(Map<String, Object> result, List<SafeLabel> labels) {
        if (labels != null) {
            result.put("labels", labels);
        }
    }

    public static boolean conflicts(String key, Map<String, Object> observation) {
        String text = observation.toString();
        return ("contact.contact.addressLine1".equals(key) && text.contains("address line 2"))
            || ("contact.contact.addressLine2".equals(key) && text.contains("address line 1"))
            || (key.startsWith("projects.project.") && (text.contains("unsupported volunteer activity")
                || text.contains("unsupported extracurricular activity") || text.contains("unsupported award history")
                || text.contains("unsupported overseas experience")));
    }

    private static void text(Map<String, Object> target, String key, String raw) {
        String safe = ProviderSemanticSanitizer.sanitize(raw);
        if (safe != null) target.put(key, safe);
    }
}
