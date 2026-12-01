package com.careerform.notification.dto.response;

import java.util.List;

import com.careerform.notification.domain.JobPosting.View;

public record PostingsResponse(List<View> postings) {
    public PostingsResponse {
        postings = List.copyOf(postings);
    }
}
