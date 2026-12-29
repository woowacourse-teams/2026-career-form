package com.careerform.formanalysis.policy.api.controller;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.common.exception.InternalErrorAsApiError;
import com.careerform.formanalysis.policy.api.dto.request.ExecutionPolicyRequest;
import com.careerform.formanalysis.policy.api.dto.response.ExecutionPolicyResponse;
import com.careerform.formanalysis.policy.application.port.ExecutionPolicySource;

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
