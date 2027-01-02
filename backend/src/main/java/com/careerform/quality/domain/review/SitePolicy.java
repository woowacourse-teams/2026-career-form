package com.careerform.quality.domain.review;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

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
        return next(version + 1, archivedAt, decidedOn, fields);
    }

    /**
     * 감시 결과를 반영한 정책. 칸 서명마다 감시가 본 AI의 새 답을 받는다.
     * 다시 보기가 붙거나 채우지 않는 칸의 결정이 풀리면 결정 버전을 올리고, 연속 횟수만 바뀌면 문서 버전만 올린다.
     */
    public SitePolicy watched(Map<String, ? extends Collection<ReviewAnswer>> freshBySignature) {
        List<PolicyField> nextFields = new ArrayList<>();
        boolean decisionChanged = false;
        for (PolicyField field : fields) {
            PolicyField compared = compared(field, freshBySignature.get(field.signature()));
            decisionChanged |= compared.released() || compared.review() != field.review();
            if (!compared.released()) {
                nextFields.add(compared);
            }
        }
        long nextVersion = decisionChanged ? version + 1 : version;
        return next(nextVersion, archivedAt, decidedOn, nextFields);
    }

    /**
     * `이 칸만 빠진 횟수`를 칸 서명별로 더한 정책. 사람이 보는 참고 값이라 결정 버전은 그대로 두고 문서 버전만 올린다.
     */
    public SitePolicy skipped(Map<String, Integer> timesBySignature) {
        List<PolicyField> nextFields = fields.stream()
            .map(field -> field.skipped(timesBySignature.getOrDefault(field.signature(), 0)))
            .toList();
        return next(version, archivedAt, decidedOn, nextFields);
    }

    /** 감시가 견주는 칸 가운데 이 요청에 나온 칸의 서명. */
    public Set<String> watchedAmong(Collection<String> signatures) {
        return fields.stream()
            .filter(PolicyField::watched)
            .map(PolicyField::signature)
            .filter(signatures::contains)
            .collect(Collectors.toUnmodifiableSet());
    }

    /** 이 정책에 없는 칸의 서명. 감시가 결정을 푼 칸을 찾을 때 쓴다. */
    public Set<String> missingFrom(SitePolicy previous) {
        Set<String> kept = fields.stream().map(PolicyField::signature).collect(Collectors.toSet());
        return previous.fields.stream()
            .map(PolicyField::signature)
            .filter(signature -> !kept.contains(signature))
            .collect(Collectors.toUnmodifiableSet());
    }

    /** 사람이 지운 정책. 결정이 더는 적용되지 않으므로 결정 버전도 올린다. */
    public SitePolicy archived(Instant now) {
        return next(version + 1, now, decidedOn, fields);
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

    /** 같은 사이트와 세대의 다음 문서. 쓸 때마다 문서 버전이 1 오른다. */
    private SitePolicy next(
        long nextVersion,
        Instant nextArchivedAt,
        String nextDecidedOn,
        List<PolicyField> nextFields
    ) {
        return new SitePolicy(id, siteId, host, generation, nextVersion, docVersion + 1, nextArchivedAt, nextDecidedOn,
            nextFields);
    }

    private static PolicyField compared(PolicyField field, Collection<ReviewAnswer> fresh) {
        if (fresh == null || !field.watched()) {
            return field;
        }
        return field.compared(fresh);
    }
}
