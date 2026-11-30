package com.careerform.notification.dto;

import java.time.Instant;

public record RegisteredPostingResponse(String id, Instant scheduledAt, long deliveries) { }
