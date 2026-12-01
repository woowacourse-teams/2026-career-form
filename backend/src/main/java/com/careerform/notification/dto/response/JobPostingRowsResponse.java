package com.careerform.notification.dto.response;

import java.util.List;

public record JobPostingRowsResponse(List<JobPostingRowResponse> postings) {
    public JobPostingRowsResponse {
        postings = List.copyOf(postings);
    }
}
