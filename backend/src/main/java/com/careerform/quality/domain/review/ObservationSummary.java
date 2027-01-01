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

    /** 사람에게 보이기 전에 쌓여야 하는 요청 수. */
    private static final long MIN_REQUESTS = 3;
    /** 그 요청이 걸쳐 있어야 하는 서로 다른 날짜 수(한국 시간). 한 사람이 하루에 여러 번 누른 것만으로는 모자라다. */
    private static final int MIN_DAYS = 2;

    public ObservationSummary {
        candidates = List.copyOf(candidates);
    }

    public static ObservationSummary from(SiteObservation observation) {
        return new ObservationSummary(observation.siteId(), observation.host(), observation.generation(),
            observation.requests(), observation.days(), observation.lastRequestedOn(), observation.candidates(),
            observation.notified());
    }

    /** 검토할 만큼 요청이 쌓였는지. */
    public boolean ripe() {
        return requests >= MIN_REQUESTS && days >= MIN_DAYS;
    }
}
