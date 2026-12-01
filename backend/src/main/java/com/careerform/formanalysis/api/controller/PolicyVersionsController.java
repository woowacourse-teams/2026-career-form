package com.careerform.formanalysis.api.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.application.port.policy.PolicyVersionSource;
import com.careerform.formanalysis.api.dto.response.PolicyVersionsResponse;
import com.careerform.formanalysis.exception.InternalErrorAsApiError;

/** Read-only view for release checks: the deployed seed's active versions next to the database's. */
@InternalErrorAsApiError
@RestController
@RequiredArgsConstructor
public final class PolicyVersionsController {
    private final PolicyVersionSource report;

    @GetMapping("/api/v1/policy-versions")
    public PolicyVersionsResponse versions() {
        return new PolicyVersionsResponse(report.entries());
    }
}
