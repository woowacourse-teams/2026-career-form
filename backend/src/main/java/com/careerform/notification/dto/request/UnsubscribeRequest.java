package com.careerform.notification.dto.request;

public record UnsubscribeRequest(String endpoint) {
    @Override public String toString() { return "UnsubscribeRequest[redacted]"; }
}
