package com.careerform.quality.domain.review;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import com.careerform.formanalysis.generic.field.domain.sitepolicy.Decision;
import com.careerform.formanalysis.generic.field.domain.sitepolicy.FieldDecision;
import com.careerform.formanalysis.generic.field.domain.sitepolicy.SiteDecisions;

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

    /** 결정이 바뀐 정책. 결정 버전을 올려 그 전 버전을 보고 만든 쓰기와 사본이 밀려나게 한다. */
    public SitePolicy redecided(String decidedOn, List<PolicyField> fields) {
        return new SitePolicy(id, siteId, host, generation, version + 1, docVersion + 1, archivedAt, decidedOn,
            fields);
    }

    /** 사람이 지운 정책. 결정이 더는 적용되지 않으므로 결정 버전도 올린다. */
    public SitePolicy archived(Instant now) {
        return new SitePolicy(id, siteId, host, generation, version + 1, docVersion + 1, now, decidedOn, fields);
    }

    public boolean archived() {
        return archivedAt != null;
    }

    public long count(Decision decision) {
        return fields.stream().filter(field -> field.decision() == decision).count();
    }

    /** 통과시킨 칸이 사용자의 검토에서 혼자 빠진 횟수의 합. */
    public long skippedAlone() {
        return fields.stream().mapToLong(PolicyField::skippedAlone).sum();
    }

    /** 칸 매칭이 읽는 형태. 보관한 정책은 결정 없이 버전만 남긴다. */
    public SiteDecisions toDecisions() {
        if (archived()) {
            return SiteDecisions.emptied(generation, version);
        }
        Map<String, FieldDecision> bySignature = new HashMap<>();
        for (PolicyField field : fields) {
            bySignature.put(field.signature(), field.toDecision());
        }
        return SiteDecisions.of(generation, version, bySignature);
    }
}
