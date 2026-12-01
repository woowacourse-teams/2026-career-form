package com.careerform.evaluation.dto.request;

import java.util.List;

import com.careerform.formanalysis.infrastructure.ai.openai.client.OpenAiChoiceModel;
import com.careerform.formanalysis.infrastructure.ai.openai.client.OpenAiChoiceModel.ResponseFormat;

public record ProviderRegistrationRequest(
    String name,
    String baseUrl,
    String keyName,
    List<String> models,
    ResponseFormat format,
    String reasoningEffort,
    int timeoutMs,
    double minConfidence
) {
}
