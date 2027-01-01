package com.careerform.quality.repository.review;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import com.careerform.quality.domain.review.ObservationSummary;
import com.careerform.quality.domain.review.PolicyVersion;
import com.careerform.quality.domain.review.ReviewDaily;
import com.careerform.quality.domain.review.SiteObservation;
import com.careerform.quality.domain.review.SitePolicy;

/** MongoDB 없이 도는 테스트용 검토 저장소. 저장소 계약 테스트를 MongoDB 구현과 똑같이 통과한다. */
public final class InMemoryReviewStore implements ReviewStore {

    private final Map<String, SiteObservation> observations = new LinkedHashMap<>();
    private final Map<String, SitePolicy> policies = new LinkedHashMap<>();
    private final Map<String, ReviewDaily> daily = new TreeMap<>();

    @Override
    public synchronized Optional<SiteObservation> activeObservation(String siteId) {
        return observations.values().stream()
            .filter(observation -> observation.siteId().equals(siteId) && observation.archivedAt() == null)
            .findFirst();
    }

    @Override
    public synchronized List<ObservationSummary> activeObservations() {
        return observations.values().stream()
            .filter(observation -> observation.archivedAt() == null)
            .map(ObservationSummary::from)
            .toList();
    }

    @Override
    public synchronized boolean insert(SiteObservation observation) {
        return observations.putIfAbsent(observation.id(), observation) == null;
    }

    @Override
    public synchronized boolean replace(SiteObservation previous, SiteObservation next, Durability durability) {
        ReviewStore.requireNextVersion(previous.id(), previous.docVersion(), next.id(), next.docVersion());
        SiteObservation stored = observations.get(previous.id());
        if (stored == null || stored.docVersion() != previous.docVersion()) {
            return false;
        }
        observations.put(next.id(), next);
        return true;
    }

    @Override
    public synchronized Optional<SitePolicy> activePolicy(String siteId) {
        return policies.values().stream()
            .filter(policy -> policy.siteId().equals(siteId) && policy.archivedAt() == null)
            .findFirst();
    }

    @Override
    public synchronized List<PolicyVersion> activePolicyVersions() {
        return policies.values().stream()
            .filter(policy -> policy.archivedAt() == null)
            .map(PolicyVersion::from)
            .toList();
    }

    @Override
    public synchronized boolean insert(SitePolicy policy) {
        return policies.putIfAbsent(policy.id(), policy) == null;
    }

    @Override
    public synchronized boolean replace(SitePolicy previous, SitePolicy next, Durability durability) {
        ReviewStore.requireNextVersion(previous.id(), previous.docVersion(), next.id(), next.docVersion());
        SitePolicy stored = policies.get(previous.id());
        if (stored == null || stored.docVersion() != previous.docVersion()) {
            return false;
        }
        policies.put(next.id(), next);
        return true;
    }

    @Override
    public synchronized long latestGeneration(String siteId) {
        long observed = observations.values().stream().filter(observation -> observation.siteId().equals(siteId))
            .map(SiteObservation::generation).max(Comparator.naturalOrder()).orElse(0L);
        long decided = policies.values().stream().filter(policy -> policy.siteId().equals(siteId))
            .map(SitePolicy::generation).max(Comparator.naturalOrder()).orElse(0L);
        return Math.max(observed, decided);
    }

    @Override
    public synchronized void addDaily(String day, long fields, long decided) {
        daily.merge(day, ReviewDaily.of(day, fields, decided), (stored, added) ->
            ReviewDaily.of(day, stored.fields() + added.fields(), stored.decided() + added.decided()));
    }

    @Override
    public synchronized List<ReviewDaily> dailySince(String day) {
        return daily.values().stream().filter(entry -> entry.day().compareTo(day) >= 0).toList();
    }

    /** 보관한 문서까지 모두 돌려준다. 테스트가 남아 있는지 확인할 때 쓴다. */
    public synchronized List<SiteObservation> allObservations() {
        return List.copyOf(observations.values());
    }

    public synchronized List<SitePolicy> allPolicies() {
        return List.copyOf(policies.values());
    }
}
