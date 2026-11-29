package com.careerform.evaluation.dto;

import java.util.List;

import com.careerform.formanalysis.infrastructure.adapter.openai.OpenAiChoiceModel;

public record ProviderRegistrationRequest(
    String name,
    String baseUrl,
    String keyName,
    List<String> models,
    OpenAiChoiceModel.ResponseFormat format,
    String reasoningEffort,
    int timeoutMs,
    double minConfidence
) {
}
