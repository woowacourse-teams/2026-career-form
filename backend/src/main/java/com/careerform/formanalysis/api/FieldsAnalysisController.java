package com.careerform.formanalysis.api;

import jakarta.validation.Valid;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.application.FieldsAnalysisService;
import com.careerform.formanalysis.dto.FieldsAnalysisRequest;
import com.careerform.formanalysis.dto.FieldsAnalysisResponse;
import com.careerform.formanalysis.dto.FieldsAnalysisResponse.Mode;
import com.careerform.formanalysis.infrastructure.persistence.mongo.ExecutionPolicyLookup;

@RestController
@RequiredArgsConstructor
public final class FieldsAnalysisController {

    private final FieldsAnalysisService service;
    @Autowired(required = false)
    private ExecutionPolicyLookup executionPolicies;

    @PostMapping("/api/v1/fields/analyze")
    public FieldsAnalysisResponse analyze(@Valid @RequestBody FieldsAnalysisRequest request) {
        var response = service.analyze(request);
        return response.executionPolicy() == null && executionPolicies != null
            && response.mode() == Mode.ADAPTER && response.blockCode() == null
            ? response.withExecutionPolicy(executionPolicies.find(request.site().host(), request.site().pathPattern())) : response;
    }
}
