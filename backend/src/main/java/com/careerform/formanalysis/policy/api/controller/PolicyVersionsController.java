package com.careerform.formanalysis.policy.api.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.common.exception.InternalErrorAsApiError;
import com.careerform.formanalysis.policy.api.dto.response.PolicyVersionsResponse;
import com.careerform.formanalysis.policy.application.port.PolicyVersionSource;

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
