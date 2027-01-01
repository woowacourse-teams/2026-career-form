package com.careerform.quality.service.review;

import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.generic.field.application.port.FieldPolicies;
import com.careerform.formanalysis.generic.field.application.port.PolicyLookup;
import com.careerform.formanalysis.generic.field.domain.signature.FieldSignatures;
import com.careerform.formanalysis.generic.field.domain.signature.SiteKey;
import com.careerform.formanalysis.generic.field.domain.sitepolicy.SiteDecisions;
import com.careerform.quality.domain.review.PolicyVersion;
import com.careerform.quality.domain.review.SitePolicy;
import com.careerform.quality.repository.review.ReviewStore;

/**
 * 적용 중인 사이트 정책을 메모리에 올려 둔 것. 칸 매칭 요청은 저장소를 기다리지 않고 이 사본만 읽는다.
 * 사이트마다 세대와 결정 버전을 함께 들고 더 낮은 쪽으로는 바꾸지 않는다. 그래서 주기 갱신이 확인이나 삭제
 * 직전에 읽은 내용을 늦게 들고 와도 확인한 정책이 사라지거나 지운 정책이 되살아나지 않는다.
 */
public final class PolicyCopy implements FieldPolicies {

    private final ReviewStore store;
    private final FieldSignatures signatures;
    private final Set<String> noPolicyHosts;
    private final Map<String, SiteDecisions> bySite = new ConcurrentHashMap<>();
    private volatile boolean loaded;

    public PolicyCopy(ReviewStore store, FieldSignatures signatures, Collection<String> noPolicyHosts) {
        this.store = store;
        this.signatures = signatures;
        this.noPolicyHosts = noPolicyHosts.stream()
            .map(host -> host.strip().toLowerCase(Locale.ROOT))
            .filter(host -> !host.isEmpty())
            .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public PolicyLookup lookUp(GenericFieldsRequest request) {
        SiteKey site = SiteKey.from(request.site());
        if (!loaded || !usesPolicy(site.host())) {
            return PolicyLookup.unavailable(site);
        }
        return PolicyLookup.of(site, signatures.of(request), decisionsOf(site.siteId()));
    }

    /** 저장소의 정책을 사본에 합친다. 결정 버전이 오른 정책만 통째로 읽는다. 읽지 못하면 예외가 나가고 사본은 그대로다. */
    public void refresh() {
        for (PolicyVersion version : store.policyVersions()) {
            raise(version);
        }
        loaded = true;
    }

    /** 쓰기가 성공한 정책을 바로 반영한다. 보관한 정책은 버전만 남긴 빈 항목이 된다. */
    public void apply(SitePolicy policy) {
        keepNewer(policy.siteId(), policy.toDecisions());
    }

    /** 저장소에서 정책을 한 번이라도 다 읽었는지. 읽기 전에는 기록, 감시, 알림, 검토 API가 멈춘다. */
    public boolean loaded() {
        return loaded;
    }

    public boolean usesPolicy(String host) {
        return !noPolicyHosts.contains(host.toLowerCase(Locale.ROOT));
    }

    public SiteDecisions decisionsOf(String siteId) {
        return bySite.getOrDefault(siteId, SiteDecisions.none());
    }

    public long policies() {
        return bySite.values().stream().filter(decisions -> !decisions.bySignature().isEmpty()).count();
    }

    public long fields() {
        return bySite.values().stream().mapToLong(decisions -> decisions.bySignature().size()).sum();
    }

    private void raise(PolicyVersion version) {
        SiteDecisions mark = SiteDecisions.emptied(version.generation(), version.version());
        if (!mark.newerThan(decisionsOf(version.siteId()))) {
            return;
        }
        if (version.archived()) {
            keepNewer(version.siteId(), mark);
            return;
        }
        store.activePolicy(version.siteId()).ifPresent(this::apply);
    }

    private void keepNewer(String siteId, SiteDecisions next) {
        bySite.merge(siteId, next, (current, candidate) -> candidate.newerThan(current) ? candidate : current);
    }
}
