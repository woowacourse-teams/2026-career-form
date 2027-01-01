package com.careerform.quality.domain.review;

import java.util.List;

/** 검토 대기를 셀 때 읽는 사이트 관측의 요약. 칸별 집계는 담지 않는다. */
public record ObservationSummary(
    String siteId,
    String host,
    long generation,
    long requests,
    int days,
    String lastRequestedOn,
    List<String> candidates,
    NotifiedMark notified
) {

    public ObservationSummary {
        candidates = List.copyOf(candidates);
    }

    public static ObservationSummary from(SiteObservation observation) {
        return new ObservationSummary(observation.siteId(), observation.host(), observation.generation(),
            observation.requests(), observation.days(), observation.lastRequestedOn(), observation.candidates(),
            observation.notified());
    }
}
