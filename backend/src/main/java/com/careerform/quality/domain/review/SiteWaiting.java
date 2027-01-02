package com.careerform.quality.domain.review;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 사이트 하나에 사람의 결정을 기다리는 칸이 몇 개인지. 저장하지 않고 관측 요약과 정책에서 그때 센다.
 *
 * @param policyVersion 적용 중인 정책의 결정 버전. 정책이 없으면 0
 * @param newFields 결정이 없는 후보 칸 수
 * @param reviewFields 통과시킨 뒤 다시 보게 된 칸 수
 */
public record SiteWaiting(
    ObservationSummary site,
    boolean hasPolicy,
    long policyVersion,
    long newFields,
    long reviewFields
) {

    public static SiteWaiting of(ObservationSummary site, Optional<SitePolicy> policy) {
        List<PolicyField> decided = policy.map(SitePolicy::fields).orElse(List.of());
        Set<String> decidedSignatures = decided.stream().map(PolicyField::signature).collect(Collectors.toSet());
        long newFields = site.candidates().stream().filter(signature -> !decidedSignatures.contains(signature)).count();
        long reviewFields = decided.stream().filter(PolicyField::review).count();
        long policyVersion = policy.map(SitePolicy::version).orElse(0L);
        return new SiteWaiting(site, policy.isPresent(), policyVersion, newFields, reviewFields);
    }

    public long fields() {
        return newFields + reviewFields;
    }

    /** 요청이 충분히 쌓였고 사람이 정할 칸이 하나라도 있어야 검토 대기다. */
    public boolean waiting() {
        return site.ripe() && fields() > 0;
    }

    /** 지금 알리면 적을 표시. 사이트 세대와 결정 버전이다. */
    public NotifiedMark mark() {
        return NotifiedMark.of(site.generation(), policyVersion);
    }

    /**
     * 지금 상태를 이미 알렸는지. 확인한 뒤 새 후보 칸이 생겼거나 다시 볼 칸이 생기면 결정 버전이 달라져 다시 알린다.
     * 같은 결정 버전에서 후보 칸만 더 쌓인 것은 다시 알리지 않는다.
     */
    public boolean notified() {
        return mark().equals(site.notified());
    }

    public ReviewCause cause() {
        if (!hasPolicy) {
            return ReviewCause.NEW_SITE;
        }
        if (reviewFields > 0) {
            return ReviewCause.MISMATCH;
        }
        return ReviewCause.NEW_FIELD;
    }
}
