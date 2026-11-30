package com.careerform.formanalysis.api;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.infrastructure.persistence.mongo.PolicyVersionReport;
import com.careerform.formanalysis.infrastructure.persistence.mongo.PolicyVersionReport.Entry;

/** Read-only view for release checks: the deployed seed's active versions next to the database's. */
@RestController
@RequiredArgsConstructor
public final class PolicyVersionsController {
    private final PolicyVersionReport report;

    public record Response(List<Entry> companies) {}

    @GetMapping("/api/v1/policy-versions")
    public Response versions() {
        return new Response(report.entries());
    }
}
