package com.careerform.quality.service.review;

import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.generic.field.application.port.FieldPolicies;
import com.careerform.formanalysis.generic.field.application.port.PolicyLookup;
import com.careerform.formanalysis.generic.field.domain.signature.FieldSignatures;
import com.careerform.formanalysis.generic.field.domain.signature.SiteKey;
import com.careerform.formanalysis.generic.field.domain.sitepolicy.FieldAnswer;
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

    private static final Logger log = LoggerFactory.getLogger(PolicyCopy.class);

    private final ReviewStore store;
    private final FieldSignatures signatures;
    private final ProfileFields profileFields;
    private final Set<String> noPolicyHosts;
    private final Map<String, SiteDecisions> bySite = new ConcurrentHashMap<>();
    private volatile boolean loaded;

    public PolicyCopy(
        ReviewStore store,
        FieldSignatures signatures,
        ProfileFields profileFields,
        Collection<String> noPolicyHosts
    ) {
        this.store = store;
        this.signatures = signatures;
        this.profileFields = profileFields;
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
        keepNewer(policy.siteId(), readable(policy));
    }

    /** 저장소에서 정책을 한 번이라도 다 읽었는지. 읽기 전에는 기록, 감시, 알림, 검토 API가 멈춘다. */
    public boolean loaded() {
        return loaded;
    }

    public boolean usesPolicy(String host) {
        return !noPolicyHosts.contains(host.toLowerCase(Locale.ROOT));
    }

    /** 이 사이트의 칸에 지금 정책으로 답하고 있는지. */
    public boolean answers(String siteId) {
        return !decisionsOf(siteId).bySignature().isEmpty();
    }

    public long policies() {
        return bySite.keySet().stream().filter(this::answers).count();
    }

    public long fields() {
        return bySite.values().stream().mapToLong(decisions -> decisions.bySignature().size()).sum();
    }

    private SiteDecisions decisionsOf(String siteId) {
        return bySite.getOrDefault(siteId, SiteDecisions.none());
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

    /**
     * 이 버전이 읽을 수 있는 결정만 올린다. 저장된 답의 조합 방식, 추론 표시, 프로필 항목 이름 가운데 이 버전이
     * 모르는 것이 있으면 그 사이트는 결정 없이 버전만 올린다. 그 사이트는 AI가 답하고 나머지 정책은 그대로 올라온다.
     */
    private SiteDecisions readable(SitePolicy policy) {
        try {
            SiteDecisions decisions = policy.toDecisions();
            if (knowsProfileFields(decisions)) {
                return decisions;
            }
            log.warn("REVIEW_POLICY_UNREADABLE siteId={} failure=UnknownProfileField", policy.siteId());
        }
        catch (IllegalArgumentException | IllegalStateException exception) {
            log.warn("REVIEW_POLICY_UNREADABLE siteId={} failure={}", policy.siteId(),
                exception.getClass().getSimpleName());
        }
        return SiteDecisions.emptied(policy.generation(), policy.version());
    }

    private boolean knowsProfileFields(SiteDecisions decisions) {
        return decisions.bySignature().values().stream()
            .flatMap(decision -> Stream.of(decision.aiAnswer(), decision.shownAnswer()))
            .map(FieldAnswer::profileFieldKey)
            .filter(Objects::nonNull)
            .allMatch(profileFields::contains);
    }

    private void keepNewer(String siteId, SiteDecisions next) {
        bySite.merge(siteId, next, (current, candidate) -> candidate.newerThan(current) ? candidate : current);
    }
}
