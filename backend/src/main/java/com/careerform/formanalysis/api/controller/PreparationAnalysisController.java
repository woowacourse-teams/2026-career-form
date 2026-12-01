package com.careerform.formanalysis.api.controller;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.domain.ClientCapabilities;
import com.careerform.formanalysis.application.service.PreparationAnalysisService;
import com.careerform.formanalysis.api.dto.request.PreparationAnalysisRequest;
import com.careerform.formanalysis.api.dto.response.PreparationAnalysisResponse;
import com.careerform.formanalysis.exception.InternalErrorAsApiError;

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
