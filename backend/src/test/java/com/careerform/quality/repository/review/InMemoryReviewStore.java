package com.careerform.quality.repository.review;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import org.springframework.dao.DataAccessResourceFailureException;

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
    private boolean unavailable;
    private int observationConflicts;
    private boolean observationWritesFail;
    private Runnable beforePolicyWrite;
    private int policyReads;

    @Override
    public synchronized Optional<SiteObservation> activeObservation(String siteId) {
        requireAvailable();
        return observations.values().stream()
            .filter(observation -> observation.siteId().equals(siteId) && observation.archivedAt() == null)
            .findFirst();
    }

    @Override
    public synchronized List<ObservationSummary> activeObservations() {
        requireAvailable();
        return observations.values().stream()
            .filter(observation -> observation.archivedAt() == null)
            .map(ObservationSummary::from)
            .toList();
    }

    @Override
    public synchronized boolean insert(SiteObservation observation) {
        requireAvailable();
        return observations.putIfAbsent(observation.id(), observation) == null;
    }

    @Override
    public synchronized boolean replace(SiteObservation previous, SiteObservation next, Durability durability) {
        requireAvailable();
        ReviewStore.requireNextVersion(previous.id(), previous.docVersion(), next.id(), next.docVersion());
        if (observationWritesFail) {
            throw new DataAccessResourceFailureException("synthetic observation write failure");
        }
        if (observationConflicts > 0) {
            observationConflicts--;
            return false;
        }
        SiteObservation stored = observations.get(previous.id());
        if (stored == null || stored.docVersion() != previous.docVersion()) {
            return false;
        }
        observations.put(next.id(), next);
        return true;
    }

    @Override
    public synchronized Optional<SitePolicy> activePolicy(String siteId) {
        requireAvailable();
        policyReads++;
        return policies.values().stream()
            .filter(policy -> policy.siteId().equals(siteId) && policy.archivedAt() == null)
            .findFirst();
    }

    @Override
    public synchronized List<SitePolicy> activePolicies() {
        requireAvailable();
        return policies.values().stream().filter(policy -> policy.archivedAt() == null).toList();
    }

    @Override
    public synchronized List<PolicyVersion> policyVersions() {
        requireAvailable();
        return policies.values().stream().map(PolicyVersion::from).toList();
    }

    @Override
    public synchronized boolean insert(SitePolicy policy) {
        runBeforePolicyWrite();
        requireAvailable();
        return policies.putIfAbsent(policy.id(), policy) == null;
    }

    @Override
    public synchronized boolean replace(SitePolicy previous, SitePolicy next, Durability durability) {
        ReviewStore.requireNextVersion(previous.id(), previous.docVersion(), next.id(), next.docVersion());
        runBeforePolicyWrite();
        requireAvailable();
        SitePolicy stored = policies.get(previous.id());
        if (stored == null || stored.docVersion() != previous.docVersion()) {
            return false;
        }
        policies.put(next.id(), next);
        return true;
    }

    @Override
    public synchronized long latestGeneration(String siteId) {
        requireAvailable();
        long observed = observations.values().stream().filter(observation -> observation.siteId().equals(siteId))
            .map(SiteObservation::generation).max(Comparator.naturalOrder()).orElse(0L);
        long decided = policies.values().stream().filter(policy -> policy.siteId().equals(siteId))
            .map(SitePolicy::generation).max(Comparator.naturalOrder()).orElse(0L);
        return Math.max(observed, decided);
    }

    @Override
    public synchronized void addDaily(String day, long fields, long decided) {
        requireAvailable();
        daily.merge(day, ReviewDaily.of(day, fields, decided), (stored, added) ->
            ReviewDaily.of(day, stored.fields() + added.fields(), stored.decided() + added.decided()));
    }

    @Override
    public synchronized List<ReviewDaily> dailySince(String day) {
        requireAvailable();
        return daily.values().stream().filter(entry -> entry.day().compareTo(day) >= 0).toList();
    }

    /** MongoDB를 읽고 쓰지 못하는 동안을 흉내 낸다. */
    public synchronized void unavailable(boolean unavailable) {
        this.unavailable = unavailable;
    }

    /** 다음 관측 바꿔 쓰기를 정한 횟수만큼 다른 쓰기와 어긋난 것으로 돌려준다. */
    public synchronized void conflictObservationWrites(int times) {
        this.observationConflicts = times;
    }

    /** 켜면 관측을 바꿔 쓰는 쓰기만 실패한다. 삭제가 정책만 보관하고 멈춘 상태를 만든다. */
    public synchronized void failObservationWrites(boolean fail) {
        this.observationWritesFail = fail;
    }

    /** 다음 정책 쓰기 직전에 한 번 돌린다. 같은 장에 먼저 도착한 다른 확인을 흉내 낸다. */
    public synchronized void beforeNextPolicyWrite(Runnable action) {
        this.beforePolicyWrite = action;
    }

    /** 정책 문서를 통째로 읽은 횟수. */
    public synchronized int policyReads() {
        return policyReads;
    }

    /** 보관한 문서까지 모두 돌려준다. 테스트가 남아 있는지 확인할 때 쓴다. */
    public synchronized List<SiteObservation> allObservations() {
        return List.copyOf(observations.values());
    }

    public synchronized List<SitePolicy> allPolicies() {
        return List.copyOf(policies.values());
    }

    private void requireAvailable() {
        if (unavailable) {
            throw new DataAccessResourceFailureException("저장소를 쓸 수 없습니다");
        }
    }

    private void runBeforePolicyWrite() {
        Runnable action = beforePolicyWrite;
        beforePolicyWrite = null;
        if (action != null) {
            action.run();
        }
    }
}
