package com.careerform.formanalysis.api;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.dto.PolicyVersionsResponse;
import com.careerform.formanalysis.infrastructure.persistence.mongo.PolicyVersionReport;

/** Read-only view for release checks: the deployed seed's active versions next to the database's. */
@RestController
@RequiredArgsConstructor
public final class PolicyVersionsController {
    private final PolicyVersionReport report;

    @GetMapping("/api/v1/policy-versions")
    public PolicyVersionsResponse versions() {
        return new PolicyVersionsResponse(report.entries());
    }
}
