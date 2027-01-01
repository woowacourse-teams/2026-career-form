package com.careerform.quality.domain.review;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 사이트 하나에 사람의 결정을 기다리는 칸이 몇 개인지. 저장하지 않고 관측 요약과 정책에서 그때 센다.
 *
 * @param newFields 결정이 없는 후보 칸 수
 * @param reviewFields 통과시킨 뒤 다시 보게 된 칸 수
 */
public record SiteWaiting(ObservationSummary site, boolean hasPolicy, long newFields, long reviewFields) {

    public static SiteWaiting of(ObservationSummary site, Optional<SitePolicy> policy) {
        List<PolicyField> decided = policy.map(SitePolicy::fields).orElse(List.of());
        Set<String> decidedSignatures = decided.stream().map(PolicyField::signature).collect(Collectors.toSet());
        long newFields = site.candidates().stream().filter(signature -> !decidedSignatures.contains(signature)).count();
        long reviewFields = decided.stream().filter(PolicyField::review).count();
        return new SiteWaiting(site, policy.isPresent(), newFields, reviewFields);
    }

    public long fields() {
        return newFields + reviewFields;
    }

    /** 요청이 충분히 쌓였고 사람이 정할 칸이 하나라도 있어야 검토 대기다. */
    public boolean waiting() {
        return site.ripe() && fields() > 0;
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
