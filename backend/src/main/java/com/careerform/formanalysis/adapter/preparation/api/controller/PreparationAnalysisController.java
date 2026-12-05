package com.careerform.formanalysis.adapter.preparation.api.controller;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.adapter.preparation.api.dto.request.ClientCapabilities;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest;
import com.careerform.formanalysis.adapter.preparation.api.dto.response.PreparationAnalysisResponse;
import com.careerform.formanalysis.adapter.preparation.application.service.PreparationAnalysisService;
import com.careerform.formanalysis.common.exception.InternalErrorAsApiError;

@InternalErrorAsApiError
@RestController
@RequiredArgsConstructor
public final class PreparationAnalysisController {

    private final PreparationAnalysisService preparationAnalysisService;

    @PostMapping("/api/v1/preparation/analyze")
    public PreparationAnalysisResponse analyze(
        @Valid @RequestBody PreparationAnalysisRequest request,
        @RequestHeader(value = "X-Career-Form-Capabilities", required = false) String capabilities
    ) {
        return preparationAnalysisService.analyze(request, ClientCapabilities.from(capabilities));
    }
}
