package com.careerform.notification.dto;

import java.util.List;

public record JobPostingRowsResponse(List<JobPostingRowResponse> postings) {
    public JobPostingRowsResponse {
        postings = List.copyOf(postings);
    }
}
