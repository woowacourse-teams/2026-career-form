package com.careerform.quality.domain.review;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * 사람이 확인을 눌러 정한 사이트의 칸별 결정 묶음. 자동으로 지우지 않고 사람이 지우면 보관한다.
 *
 * @param id `siteId:세대`
 * @param version 결정 버전. 결정이 바뀌는 쓰기(확인, 다시 보기 붙임, 결정 풀기, 삭제)에서만 오른다
 * @param docVersion 쓸 때마다 1씩 오르는 문서 버전. 읽은 버전이 그대로일 때만 바꿔 쓴다
 * @param archivedAt 보관한 때. 없으면 적용 중이다
 * @param decidedOn 마지막으로 확인한 날짜(한국 시간)
 */
@Document("quality_review_policies")
public record SitePolicy(
    @Id String id,
    String siteId,
    String host,
    long generation,
    long version,
    long docVersion,
    Instant archivedAt,
    String decidedOn,
    List<PolicyField> fields
) {

    private static final long FIRST_VERSION = 1;

    public SitePolicy {
        Objects.requireNonNull(id);
        Objects.requireNonNull(siteId);
        Objects.requireNonNull(host);
        fields = fields == null ? List.of() : List.copyOf(fields);
    }

    /** 사이트의 첫 확인으로 만드는 정책. */
    public static SitePolicy decide(String siteId, String host, long generation, String decidedOn,
        List<PolicyField> fields) {
        return new SitePolicy(SiteObservation.idOf(siteId, generation), siteId, host, generation, FIRST_VERSION, 0,
            null, decidedOn, fields);
    }

    /** 사람이 지운 정책. 결정이 더는 적용되지 않으므로 결정 버전도 올린다. */
    public SitePolicy archived(Instant now) {
        return new SitePolicy(id, siteId, host, generation, version + 1, docVersion + 1, now, decidedOn, fields);
    }
}
