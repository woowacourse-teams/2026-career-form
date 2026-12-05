package com.careerform.formanalysis.adapter.field.api.controller;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest;
import com.careerform.formanalysis.adapter.field.api.dto.response.FieldsAnalysisResponse;
import com.careerform.formanalysis.adapter.field.application.service.FieldsAnalysisService;
import com.careerform.formanalysis.common.exception.InternalErrorAsApiError;

@InternalErrorAsApiError
@RestController
@RequiredArgsConstructor
public final class FieldsAnalysisController {

    private final FieldsAnalysisService fieldsAnalysisService;

    @PostMapping("/api/v1/fields/analyze")
    public FieldsAnalysisResponse analyze(@Valid @RequestBody FieldsAnalysisRequest request) {
        return fieldsAnalysisService.analyze(request);
    }
}
