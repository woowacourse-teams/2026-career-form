package com.careerform.quality.controller;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

import com.careerform.quality.exception.QualityAdmissionException;
import com.careerform.quality.filter.QualityApiFilter;
import com.careerform.quality.service.QualityAsyncService;
import com.careerform.quality.service.QualityRegistration.Credentials;
import com.careerform.quality.service.review.ExecutionReports;
import com.careerform.quality.dto.request.QualityRegistrationRequest;
import com.careerform.quality.dto.request.QualityReportRequest;

@RestController
@ConditionalOnProperty(prefix = "career-form.quality", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
public final class QualityReportingController {
    private final QualityAsyncService observations;
    private final ExecutionReports executionReports;

    @PostMapping("/api/v1/quality/executions")
    public ResponseEntity<Credentials> register(@RequestBody QualityRegistrationRequest input) {
        return ResponseEntity.status(201).body(observations.register(input));
    }

    @ExceptionHandler(QualityAdmissionException.class)
    public ResponseEntity<Map<String, String>> unavailable(QualityAdmissionException exception) {
        return ResponseEntity.status(exception.status()).body(Map.of("error", "QUALITY_UNAVAILABLE"));
    }

    @PostMapping("/api/v1/quality/executions/{runId}/report")
    public ResponseEntity<Void> report(@PathVariable String runId, @RequestBody QualityReportRequest report, HttpServletRequest request) {
        executionReports.report(runId, QualityApiFilter.bearer(request), report.entries());
        return ResponseEntity.accepted().build();
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> invalid() { return ResponseEntity.badRequest().body(Map.of("error", "INVALID_REPORT")); }
}
