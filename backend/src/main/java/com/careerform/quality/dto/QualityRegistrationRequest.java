package com.careerform.quality.dto;

public record QualityRegistrationRequest(String clientRun, String key) {
    @Override public String toString() { return "QualityRegistrationRequest[redacted]"; }
}
