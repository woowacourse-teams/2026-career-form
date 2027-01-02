package com.careerform.quality.service.review;

import static com.careerform.formanalysis.generic.field.domain.rule.RuleConditions.allFields;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.generic.field.application.port.Exchange;
import com.careerform.formanalysis.generic.field.application.port.PolicyLookup;
import com.careerform.formanalysis.generic.field.application.port.Reasked;
import com.careerform.formanalysis.generic.field.domain.FieldMapping;
import com.careerform.quality.domain.review.ReviewAnswer;
import com.careerform.quality.domain.review.SiteObservation;
import com.careerform.quality.domain.review.SitePolicy;
import com.careerform.quality.repository.review.ReviewStore;
import com.careerform.quality.repository.review.ReviewStore.Durability;

/**
 * 통과시킨 정책이 아직 맞는지 본다. 사이트마다 정책이 칸을 정한 요청 5건 가운데 1건을 응답 뒤에 AI에 다시 물어,
 * 그 답을 정책에 든 AI 자리의 답과 견주고 연속으로 다른 칸을 사람에게 다시 올린다.
 * 기록 스레드에서만 부르고, 다시 물어 받은 답은 견주는 데만 쓴다.
 */
@RequiredArgsConstructor
public final class PolicyWatch {

    private static final Logger log = LoggerFactory.getLogger(PolicyWatch.class);
    /** 다른 쓰기와 겹쳐 어긋났을 때 다시 읽어 쓰는 횟수. */
    private static final int WRITE_ATTEMPTS = 5;

    private final ReviewStore store;
    private final PolicyCopy copy;
    private final WatchTurns turns;
    private final AtomicLong calls = new AtomicLong();

    public void watch(Exchange exchange) {
        PolicyLookup lookup = exchange.lookup();
        if (lookup.decidedCandidateIds().isEmpty()) {
            return;
        }
        if (!turns.take(lookup.site().siteId(), exchange.callFailed())) {
            return;
        }
        // AI를 부르기 전에 견줄 칸이 남아 있는지 본다. 지웠거나 그사이 결정이 바뀐 정책에는 호출을 쓰지 않는다.
        if (watchedNow(lookup).isEmpty()) {
            return;
        }
        Reasked reasked = exchange.reask().get();
        calls.addAndGet(reasked.modelCalls());
        apply(lookup, freshBySignature(exchange, reasked));
    }

    /** 감시가 부른 AI 호출 수. */
    public long calls() {
        return calls.get();
    }

    private Set<String> watchedNow(PolicyLookup lookup) {
        return current(lookup)
            .map(policy -> policy.watchedAmong(lookup.signatures().values()))
            .orElse(Set.of());
    }

    /**
     * 그 요청이 쓴 세대와 결정 버전의 정책. 그사이 확인, 다시 보기 붙임, 삭제가 있었으면 없다.
     * 정책 문서를 새로 만들지 않으므로 지운 정책이 늦게 온 감시 결과로 되살아나지 않는다.
     */
    private Optional<SitePolicy> current(PolicyLookup lookup) {
        return store.activePolicy(lookup.site().siteId())
            .filter(policy -> policy.generation() == lookup.decisions().generation())
            .filter(policy -> policy.version() == lookup.decisions().version());
    }

    private void apply(PolicyLookup lookup, Map<String, Set<ReviewAnswer>> fresh) {
        for (int attempt = 0; attempt < WRITE_ATTEMPTS; attempt++) {
            Optional<SitePolicy> policy = current(lookup);
            if (policy.isEmpty()) {
                return;
            }
            if (settled(policy.get(), policy.get().watched(fresh))) {
                return;
            }
        }
        log.warn("REVIEW_WATCH_DROPPED attempts={}", WRITE_ATTEMPTS);
    }

    /**
     * 이번 감시 결과의 처리가 끝났는지. 읽은 문서 버전이 그대로일 때만 쓰고, 다른 쓰기와 어긋나면 false를 돌려
     * 다시 읽게 한다. 바뀐 것이 없으면 쓰지 않고 끝낸다.
     */
    private boolean settled(SitePolicy policy, SitePolicy next) {
        if (next.fields().equals(policy.fields())) {
            return true;
        }
        if (next.version() == policy.version()) {
            return store.replace(policy, next, Durability.ACKNOWLEDGED);
        }
        return decisionChangeSettled(policy, next);
    }

    /**
     * 결정이 바뀌는 쓰기. 결정을 푸는 칸은 관측을 먼저 보관하고, 보관하지 못하면 이번에는 정책을 쓰지 않고 끝낸다.
     * 결정이 남아 있어 다음 감시가 다시 한다. 저장에 성공한 뒤에만 사본을 고친다.
     */
    private boolean decisionChangeSettled(SitePolicy policy, SitePolicy next) {
        if (!observationsArchived(policy.siteId(), next.missingFrom(policy))) {
            return true;
        }
        if (!store.replace(policy, next, Durability.JOURNALED)) {
            return false;
        }
        copy.apply(next);
        return true;
    }

    /** 결정이 풀리는 칸의 지금까지 관측을 보관으로 옮긴다. 옮길 것이 없으면 한 것으로 본다. */
    private boolean observationsArchived(String siteId, Set<String> released) {
        if (released.isEmpty()) {
            return true;
        }
        for (int attempt = 0; attempt < WRITE_ATTEMPTS; attempt++) {
            Optional<SiteObservation> observation = store.activeObservation(siteId)
                .filter(found -> found.observes(released));
            if (observation.isEmpty()) {
                return true;
            }
            if (store.replace(observation.get(), observation.get().fieldsArchived(released), Durability.JOURNALED)) {
                return true;
            }
        }
        log.warn("REVIEW_WATCH_RELEASE_DROPPED attempts={}", WRITE_ATTEMPTS);
        return false;
    }

    /** 주 공급자가 모든 질문에 답한 섹션의 칸만 칸 서명별로 모은다. 나머지 섹션은 견주지 않는다. */
    private static Map<String, Set<ReviewAnswer>> freshBySignature(Exchange exchange, Reasked reasked) {
        Map<String, Set<ReviewAnswer>> fresh = new HashMap<>();
        exchange.request().sections().stream()
            .filter(section -> reasked.completeSections().contains(section.sectionId()))
            .flatMap(section -> allFields(section).stream())
            .forEach(candidate -> {
                String signature = exchange.lookup().signatures().get(candidate.candidateId());
                FieldMapping answer = reasked.aiSlot().get(candidate.candidateId());
                if (signature != null && answer != null) {
                    fresh.computeIfAbsent(signature, ignored -> new HashSet<>()).add(ObservationFold.aiAnswer(answer));
                }
            });
        return fresh;
    }
}
