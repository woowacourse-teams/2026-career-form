package com.careerform.notification.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import com.careerform.notification.domain.DeliveryProgress;
import com.careerform.notification.domain.DeliverySummary;
import com.careerform.notification.domain.JobPosting;
import com.careerform.notification.domain.PushDelivery;
import com.careerform.notification.domain.PushDelivery.Status;
import com.careerform.notification.domain.PushSubscription;

/** 공고·구독·발송 저장소 포트. 선점과 완료는 비교 후 교체 의미를 가진다. */
public interface NotificationStore {
    public boolean insertPosting(JobPosting posting);

    public Optional<JobPosting> findPosting(String id);

    public Optional<JobPosting> findPostingByLink(String link);

    public List<JobPosting> listPostings();

    public List<JobPosting> listOpenPostings(Instant now);

    public boolean deletePosting(String id);

    /** 완료 표시가 false이고 마감 전(closesAt > now)인 공고를 등록 시각 순으로 limit개. 완료 표시가 없는 기존 공고는 빠진다. */
    public List<JobPosting> findIncompletePostings(Instant now, int limit);

    /** 완료 표시가 false인 공고만 true로 바꾼다. 바꿨으면 true다. */
    public boolean markDeliveriesReady(String id);

    public boolean insertSubscription(PushSubscription subscription);

    public Optional<PushSubscription> findSubscription(String id);

    public Optional<PushSubscription> findSubscriptionByEndpoint(String endpoint);

    public List<String> subscriptionIds();

    /** 구독의 받을 직무와 갱신 시각을 바꾼다. roles가 null이면 미선택으로 저장하고, 없는 구독이면 false다. */
    public boolean updateSubscriptionRoles(String id, List<String> roles, Instant updatedAt);

    /** roles가 하나라도 겹치는 선택 구독과 roles가 없거나 빈 미선택 구독의 id. 겹치지 않는 선택 구독은 뺀다. */
    public List<String> subscriptionIdsForRoles(Collection<String> roles);

    /** subscriptionIdsForRoles 조건에 가입 시각(registeredAt)이 registeredBy와 같거나 앞선 조건을 더한 id. roles가 null이면 직무와 상관없이 그 시각까지 가입한 모든 구독이다. */
    public List<String> subscriptionIdsForRolesRegisteredBy(Collection<String> roles, Instant registeredBy);

    /** roles가 1개 이상인 구독 수. */
    public long countSubscriptionsWithRoles();

    public boolean deleteSubscription(String id);

    public boolean deleteSubscriptionByEndpoint(String endpoint);

    /** 공고 × 구독 쌍이 이미 있는 문서는 건너뛴다. */
    public void insertDeliveries(List<PushDelivery> deliveries);

    public Optional<PushDelivery> findDelivery(String id);

    /** 예정 시각이 지난 대기 건과 리스가 만료된 발송 중 건. */
    public List<PushDelivery> findDueDeliveries(Instant now, int limit);

    /** 관측한 상태와 기한 조건이 그대로일 때만 발송 중으로 바꾼다. 실패하면 비어 있다. */
    public Optional<PushDelivery> claimDelivery(PushDelivery observed, Instant now, Instant leaseUntil);

    /** 선점한 리스와 시도 횟수가 그대로일 때만 다음 상태로 바꾼다. */
    public boolean completeDelivery(PushDelivery claimed, PushDelivery next);

    public long deletePendingDeliveries(String postingId);

    public DeliveryProgress deliveryProgress(String postingId);

    /** 예정 시각이 [from, to)인 발송의 요약. 수락 지연은 lastAttemptAt - scheduledAt이다. */
    public DeliverySummary summarizeDeliveries(Instant from, Instant to);

    public long countPostingsRegisteredBetween(Instant from, Instant to);

    public long countSubscriptions();

    public long countDeliveries(Status status);
}
