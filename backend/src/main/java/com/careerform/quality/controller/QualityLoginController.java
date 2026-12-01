package com.careerform.quality.controller;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

import com.careerform.quality.dto.request.QualityLoginRequest;
import com.careerform.quality.service.QualityAccess;
import com.careerform.quality.service.QualityAccess.Login;

@RestController
@ConditionalOnProperty(prefix = "career-form.quality", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
public final class QualityLoginController {
    private final QualityAccess access;

    @PostMapping("/api/v1/quality/login")
    public ResponseEntity<Map<String, String>> login(@RequestBody QualityLoginRequest credentials, HttpServletRequest request) {
        Login login = access.login(credentials.password(), request.getRemoteAddr());
        return switch (login.status()) {
            case OK -> ResponseEntity.ok().body(Map.of("claimant", access.claimant(null)));
            case NOT_CONFIGURED -> ResponseEntity.status(503).body(Map.of("error", "NOT_CONFIGURED"));
            case THROTTLED -> ResponseEntity.status(429).body(Map.of("error", "THROTTLED"));
            case INVALID -> ResponseEntity.status(401).body(Map.of("error", "INVALID"));
        };
    }

    @PostMapping("/api/v1/quality/logout")
    public ResponseEntity<Void> logout() { return ResponseEntity.noContent().build(); }
}
