package com.careerform.quality.domain.review;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * 사이트 한 곳에서 칸 매칭 요청이 올 때마다 쌓는 집계. 자동으로 지우지 않고 사람이 지우면 보관한다.
 *
 * @param id `siteId:세대`
 * @param docVersion 쓸 때마다 1씩 오르는 문서 버전. 읽은 버전이 그대로일 때만 바꿔 쓴다
 * @param archivedAt 보관한 때. 없으면 모으는 중이다
 * @param days 요청이 온 서로 다른 날짜(한국 시간) 수
 * @param candidates 후보 칸의 서명. 검토 대기를 셀 때 칸 전체를 읽지 않으려고 따로 둔다
 * @param notified 검토 대기를 알렸을 때의 표시
 * @param archivedFields 결정이 풀려 처음부터 다시 모으는 칸의 지난 관측
 */
@Document("quality_review_observations")
public record SiteObservation(
    @Id String id,
    String siteId,
    String host,
    long generation,
    long docVersion,
    Instant archivedAt,
    long requests,
    int days,
    String lastRequestedOn,
    List<ObservedField> fields,
    List<String> candidates,
    NotifiedMark notified,
    List<ObservedField> archivedFields
) {

    public SiteObservation {
        Objects.requireNonNull(id);
        Objects.requireNonNull(siteId);
        Objects.requireNonNull(host);
        fields = fields == null ? List.of() : List.copyOf(fields);
        candidates = candidates == null ? List.of() : List.copyOf(candidates);
        archivedFields = archivedFields == null ? List.of() : List.copyOf(archivedFields);
    }

    public static String idOf(String siteId, long generation) {
        return siteId + ":" + generation;
    }

    /** 아직 아무것도 쌓이지 않은 새 세대의 관측. */
    public static SiteObservation start(String siteId, String host, long generation) {
        return new SiteObservation(idOf(siteId, generation), siteId, host, generation, 0, null, 0, 0, null,
            List.of(), List.of(), null, List.of());
    }

    public SiteObservation archived(Instant now) {
        return new SiteObservation(id, siteId, host, generation, docVersion + 1, now, requests, days,
            lastRequestedOn, fields, candidates, notified, archivedFields);
    }

    public SiteObservation marked(NotifiedMark mark) {
        return new SiteObservation(id, siteId, host, generation, docVersion + 1, archivedAt, requests, days,
            lastRequestedOn, fields, candidates, mark, archivedFields);
    }
}
