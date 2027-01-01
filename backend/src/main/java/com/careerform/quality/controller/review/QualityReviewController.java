package com.careerform.quality.controller.review;

import java.util.Map;

import jakarta.validation.Valid;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

import com.careerform.quality.dto.request.ReviewDecisionRequest;
import com.careerform.quality.dto.response.ReviewDecisionResponse;
import com.careerform.quality.dto.response.ReviewPoliciesResponse;
import com.careerform.quality.dto.response.ReviewSheetResponse;
import com.careerform.quality.dto.response.ReviewSheetsResponse;
import com.careerform.quality.dto.response.ReviewSummaryResponse;
import com.careerform.quality.exception.ReviewException;
import com.careerform.quality.service.review.ReviewDecisions;
import com.careerform.quality.service.review.ReviewSheets;
import com.careerform.quality.service.review.SiteDeletion;

/** 검토 페이지가 부르는 API. 로그인은 기존 quality 필터가 맡는다. */
@RestController
@ConditionalOnProperty(prefix = "career-form.quality", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
public final class QualityReviewController {

    private static final String ERROR = "error";
    private static final String STORE_UNAVAILABLE = "STORE_UNAVAILABLE";
    private static final int SERVICE_UNAVAILABLE = 503;

    private final ReviewSheets reviewSheets;
    private final ReviewDecisions reviewDecisions;
    private final SiteDeletion siteDeletion;

    @GetMapping("/api/v1/quality/review/summary")
    public ReviewSummaryResponse summary() {
        return reviewSheets.summary();
    }

    @GetMapping("/api/v1/quality/review/sheets")
    public ReviewSheetsResponse sheets() {
        return reviewSheets.sheets();
    }

    @GetMapping("/api/v1/quality/review/sheets/{siteId}")
    public ReviewSheetResponse sheet(@PathVariable String siteId) {
        return reviewSheets.sheet(siteId);
    }

    @PostMapping("/api/v1/quality/review/sheets/{siteId}/decision")
    public ReviewDecisionResponse decide(
        @PathVariable String siteId,
        @Valid @RequestBody ReviewDecisionRequest request
    ) {
        return reviewDecisions.decide(siteId, request);
    }

    @GetMapping("/api/v1/quality/review/policies")
    public ReviewPoliciesResponse policies() {
        return reviewSheets.policies();
    }

    @DeleteMapping("/api/v1/quality/review/sites/{siteId}")
    public ResponseEntity<Void> delete(@PathVariable String siteId) {
        siteDeletion.delete(siteId);
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(ReviewException.class)
    public ResponseEntity<Map<String, String>> rejected(ReviewException exception) {
        return ResponseEntity.status(exception.reason().status()).body(Map.of(ERROR, exception.reason().name()));
    }

    /** MongoDB를 읽거나 쓰지 못했다. 쓰기였다면 저장됐는지 알 수 없으므로 화면은 장을 다시 연다. */
    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<Map<String, String>> storeUnavailable() {
        return ResponseEntity.status(SERVICE_UNAVAILABLE).body(Map.of(ERROR, STORE_UNAVAILABLE));
    }
}
