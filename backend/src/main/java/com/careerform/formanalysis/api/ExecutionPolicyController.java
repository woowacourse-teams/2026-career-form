package com.careerform.formanalysis.api;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.dto.ExecutionPolicyRequest;
import com.careerform.formanalysis.dto.ExecutionPolicyResponse;
import com.careerform.formanalysis.infrastructure.persistence.mongo.ExecutionPolicyLookup;

@RestController
@RequiredArgsConstructor
public final class ExecutionPolicyController {
    private final ExecutionPolicyLookup policies;

    @PostMapping("/api/v1/execution-policy")
    public ExecutionPolicyResponse lookup(@Valid @RequestBody ExecutionPolicyRequest request) {
        return new ExecutionPolicyResponse(policies.find(request.host(), request.pathPattern()));
    }
}
