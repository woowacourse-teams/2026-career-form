package com.careerform.formanalysis.api.controller;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.application.port.policy.ExecutionPolicySource;
import com.careerform.formanalysis.api.dto.request.ExecutionPolicyRequest;
import com.careerform.formanalysis.api.dto.response.ExecutionPolicyResponse;
import com.careerform.formanalysis.exception.InternalErrorAsApiError;

@InternalErrorAsApiError
@RestController
@RequiredArgsConstructor
public final class ExecutionPolicyController {
    private final ExecutionPolicySource policies;

    @PostMapping("/api/v1/execution-policy")
    public ExecutionPolicyResponse lookup(@Valid @RequestBody ExecutionPolicyRequest request) {
        return new ExecutionPolicyResponse(policies.find(request.host(), request.pathPattern()));
    }
}
