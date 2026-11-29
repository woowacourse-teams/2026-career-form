package com.careerform.notification.dto;

public record UnsubscribeRequest(String endpoint) {
    @Override public String toString() { return "UnsubscribeRequest[redacted]"; }
}
