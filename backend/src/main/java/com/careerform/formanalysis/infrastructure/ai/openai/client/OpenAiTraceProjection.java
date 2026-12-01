package com.careerform.formanalysis.infrastructure.ai.openai.client;

import java.util.LinkedHashMap;
import java.util.Map;

import com.openai.models.completions.CompletionUsage;
import org.springframework.ai.chat.model.ChatResponse;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import com.careerform.formanalysis.domain.SupportedProfileFields;
import com.careerform.formanalysis.application.port.InteractionDecisionProvider;
import com.careerform.formanalysis.application.port.InteractionDecisionProvider.Batch;
import com.careerform.formanalysis.infrastructure.ai.ProviderTraceProjection;
import com.careerform.formanalysis.infrastructure.ai.openai.resolver.OpenAiActionResolver;
import com.careerform.formanalysis.infrastructure.ai.openai.resolver.OpenAiActionResolver.ActionInput;
import com.careerform.formanalysis.infrastructure.ai.openai.resolver.OpenAiActionResolver.ActionOutput;
import com.careerform.formanalysis.infrastructure.ai.openai.resolver.OpenAiFieldMappingResolver;
import com.careerform.formanalysis.infrastructure.ai.openai.resolver.OpenAiFieldMappingResolver.FieldInput;
import com.careerform.formanalysis.infrastructure.ai.openai.resolver.OpenAiFieldMappingResolver.FieldOutput;
import com.careerform.formanalysis.infrastructure.ai.openai.resolver.OpenAiInteractionDecisionProvider;
import com.careerform.formanalysis.infrastructure.ai.openai.resolver.OpenAiInteractionDecisionProvider.ProviderOutput;

public final class OpenAiTraceProjection {
    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final SupportedProfileFields FIELDS = new SupportedProfileFields();
    private final ProviderTraceProjection values = new ProviderTraceProjection();
    private final Map<String, Object> inputs;
    private final boolean supported;

    public OpenAiTraceProjection(String prompt, Object input, Class<?> outputType, String json) {
        String expected = expectedPrompt(input, outputType);
        if (expected == null) {
            inputs = Map.of("projection", "UNSUPPORTED_INPUT");
            supported = false;
        } else if (!expected.equals(prompt)) {
            inputs = Map.of("projection", "UNRECOGNIZED_PROMPT");
            supported = false;
        } else if (json.length() > ProviderTraceProjection.MAX_JSON_CHARS) {
            inputs = Map.of("system", expected, "projection", "INPUT_LIMIT");
            supported = false;
        } else {
            JsonNode tree = MAPPER.readTree(json);
            values.collectIdentifiers(tree);
            inputs = Map.of("system", expected, "user", values.object(tree));
            supported = true;
        }
    }

    public Map<String, Object> inputs() { return inputs; }

    public Map<String, Object> output(String json, ChatResponse response, String requestedModel) {
        if (!supported) return Map.of("projection", "UNSUPPORTED_OUTPUT");
        if (json.length() > ProviderTraceProjection.MAX_JSON_CHARS) return Map.of("projection", "OUTPUT_LIMIT");
        Map<String, Object> output = new LinkedHashMap<>();
        output.put("result", values.object(MAPPER.readTree(json)));
        if (response.getMetadata() != null) {
            String model = response.getMetadata().getModel();
            if (model != null && !model.isBlank()) output.put("model",
                requestedModel.equals(model) ? requestedModel : "UNRECOGNIZED_MODEL");
        }
        return Map.copyOf(output);
    }

    public static Map<String, Number> usage(ChatResponse response) {
        if (response == null || response.getMetadata() == null || response.getMetadata().getUsage() == null
            || !(response.getMetadata().getUsage().getNativeUsage() instanceof CompletionUsage nativeUsage)) return Map.of();
        Map<String, Number> usage = new LinkedHashMap<>();
        nativeUsage._promptTokens().asKnown().filter(value -> value >= 0).ifPresent(value -> usage.put("input_tokens", value));
        nativeUsage._completionTokens().asKnown().filter(value -> value >= 0).ifPresent(value -> usage.put("output_tokens", value));
        nativeUsage._totalTokens().asKnown().filter(value -> value >= 0).ifPresent(value -> usage.put("total_tokens", value));
        return Map.copyOf(usage);
    }

    private static String expectedPrompt(Object input, Class<?> outputType) {
        if (input instanceof ActionInput && outputType == ActionOutput.class)
            return OpenAiActionResolver.SYSTEM_PROMPT;
        if (input instanceof FieldInput && outputType == FieldOutput.class)
            return OpenAiFieldMappingResolver.SYSTEM_PROMPT.formatted(FIELDS.promptCatalog(), FIELDS.promptGuidance());
        if (input instanceof Batch && outputType == ProviderOutput.class)
            return OpenAiInteractionDecisionProvider.SYSTEM_PROMPT;
        return null;
    }
}
