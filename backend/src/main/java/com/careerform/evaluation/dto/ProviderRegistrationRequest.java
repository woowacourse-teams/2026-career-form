package com.careerform.evaluation.dto;

import java.util.List;

import com.careerform.formanalysis.infrastructure.adapter.openai.OpenAiChoiceModel;
import com.careerform.formanalysis.infrastructure.adapter.openai.OpenAiChoiceModel.ResponseFormat;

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
