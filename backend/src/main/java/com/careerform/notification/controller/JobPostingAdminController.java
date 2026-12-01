package com.careerform.notification.controller;

import java.time.Instant;
import java.util.Map;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

import com.careerform.notification.service.JobPostingService;
import com.careerform.notification.service.JobPostingService.Draft;
import com.careerform.notification.service.JobPostingService.Duplicate;
import com.careerform.notification.service.JobPostingService.InvalidPosting;
import com.careerform.notification.service.JobPostingService.InvalidRange;
import com.careerform.notification.dto.request.JobPostingRegistrationRequest;
import com.careerform.notification.dto.response.JobPostingRowResponse;
import com.careerform.notification.dto.response.JobPostingRowsResponse;
import com.careerform.notification.dto.response.RegisteredPostingResponse;
import com.careerform.notification.dto.response.SummaryResponse;
import com.careerform.notification.service.JobPostingService.Outcome;

/** 팀용 공고 관리 API. 경로는 QualityApiFilter가 품질 관리 비밀번호로 보호한다. */
@RestController
@ConditionalOnProperty(prefix = "career-form.notification", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
public final class JobPostingAdminController {
    private final JobPostingService postings;

    /** 기간별 요약. 집계값만 돌려주고 endpoint·키·링크는 내지 않는다. */
    @GetMapping("/api/v1/notifications/admin/summary")
    public SummaryResponse summary(@RequestParam Instant from, @RequestParam Instant to) {
        return SummaryResponse.from(postings.summary(from, to));
    }

    @GetMapping("/api/v1/notifications/admin/postings")
    public JobPostingRowsResponse list() {
        return new JobPostingRowsResponse(postings.list().stream().map(JobPostingRowResponse::from).toList());
    }

    @PostMapping("/api/v1/notifications/admin/postings")
    public ResponseEntity<?> register(@RequestBody JobPostingRegistrationRequest registration) {
        Outcome outcome = postings.register(Draft.of(registration.company(), registration.roles(), registration.link(),
            registration.opensAt(), registration.closesAt()));
        return switch (outcome) {
            case JobPostingService.Registered registered -> ResponseEntity.status(201)
                .body(new RegisteredPostingResponse(
                    registered.posting().id(), registered.posting().scheduledAt(), registered.deliveries()));
            case Duplicate duplicate -> ResponseEntity.status(409)
                .body(Map.of("error", "DUPLICATE_LINK", "postingId", duplicate.existingId()));
        };
    }

    @DeleteMapping("/api/v1/notifications/admin/postings/{id}")
    public ResponseEntity<Map<String, String>> delete(@PathVariable String id) {
        if (!id.matches("[0-9a-f]{32}") || !postings.delete(id)) {
            return ResponseEntity.status(404).body(Map.of("error", "POSTING_NOT_FOUND"));
        }
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(InvalidRange.class)
    public ResponseEntity<Map<String, String>> invalidRange() { return ResponseEntity.badRequest().body(Map.of("error", "INVALID_RANGE")); }

    @ExceptionHandler(InvalidPosting.class)
    public ResponseEntity<Map<String, String>> invalid(InvalidPosting exception) {
        return ResponseEntity.badRequest().body(Map.of("error", "INVALID_POSTING", "reason", exception.reason()));
    }
}
