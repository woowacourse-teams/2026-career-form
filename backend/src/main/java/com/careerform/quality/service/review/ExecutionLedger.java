package com.careerform.quality.service.review;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.generic.field.application.port.Exchange;
import com.careerform.formanalysis.generic.field.application.port.PolicyLookup;
import com.careerform.formanalysis.generic.field.domain.sitepolicy.Decision;
import com.careerform.quality.QualityCollectionService.Report;
import com.careerform.quality.domain.QualityExecution.ClientState;
import com.careerform.quality.domain.QualityExecution.Reason;
import com.careerform.quality.domain.QualityExecution.Status;
import com.careerform.quality.domain.review.SitePolicy;
import com.careerform.quality.repository.review.ReviewStore;
import com.careerform.quality.repository.review.ReviewStore.Durability;

/**
 * 실행 대응표. 정책이 통과시킨 칸이 든 칸 매칭 응답을 스냅숏별로 기억했다가, 확장이 보내는 실행 결과 보고로
 * 그 칸이 사용자의 검토에서 빠졌는지를 실행별로 모으고, 실행이 끝났다는 보고에서 `이 칸만 빠진 횟수`를 한 번 센다.
 * 요청 단위 식별자를 담으므로 메모리에만 1시간 두고 DB에 쓰지 않는다. 재시작하면 진행 중이던 실행은 세지 못한다.
 */
@RequiredArgsConstructor
public final class ExecutionLedger {

    private static final Logger log = LoggerFactory.getLogger(ExecutionLedger.class);
    /** 응답과 실행을 기억하는 시간. 응답 뒤 이 시간이 지나 끝난 실행은 세지 않는다. */
    private static final Duration KEPT = Duration.ofHours(1);
    /** 기억하는 응답과 실행의 수. 넘치면 가장 오래된 것부터 잊는다. */
    private static final int MAX_ENTRIES = 1_000;
    /** 다른 쓰기와 겹쳐 어긋났을 때 다시 읽어 쓰는 횟수. */
    private static final int WRITE_ATTEMPTS = 5;

    private final ReviewStore store;
    private final RecorderQueue queue;
    private final Clock clock;
    private final Map<String, Answered> answered = new LinkedHashMap<>();
    private final Map<String, Run> runs = new LinkedHashMap<>();

    /** 정책이 통과시킨 칸이 든 응답을 적는다. 요청 스레드에서 부르고 메모리에만 적는다. */
    public void answered(Exchange exchange) {
        Answered entry = Answered.of(exchange.lookup(), clock.instant());
        if (entry.approved().isEmpty()) {
            return;
        }
        remember(exchange.request().snapshotId(), entry);
    }

    /**
     * 실행 결과 보고를 받은 직후에 부른다. 보고마다 정책이 통과시킨 칸의 상태를 실행별로 모으고,
     * 실행이 끝났다는 보고면 센 뒤 그 실행의 대응표를 지운다. 같은 보고가 다시 와도 대응표가 없어 다시 세지 않는다.
     * 정책에 적는 일은 기록 스레드에 넘겨 보고를 받는 요청이 DB를 기다리지 않게 한다.
     */
    public void reported(String runId, List<Report> reports) {
        collect(runId, reports).forEach(skipped -> queue.offer(() -> count(skipped)));
    }

    private synchronized void remember(String snapshotId, Answered entry) {
        forget(entry.at());
        // 같은 스냅숏이 다시 오면 새 응답을 뒤에 다시 넣어 오래된 차례대로 잊게 한다.
        answered.remove(snapshotId);
        answered.put(snapshotId, entry);
        trim(answered);
    }

    private synchronized List<Skipped> collect(String runId, List<Report> reports) {
        Instant now = clock.instant();
        forget(now);
        Run run = runs.getOrDefault(runId, Run.started(now));
        for (Report report : reports) {
            run = run.reported(report, Optional.ofNullable(report.snapshotId()).map(answered::get));
            if (report.finished() != null) {
                return finish(runId, run, report.finished());
            }
        }
        runs.put(runId, run);
        trim(runs);
        return List.of();
    }

    /** 끝난 실행과 그 실행이 쓴 응답을 대응표에서 지우고, 완료로 끝났으면 셀 것을 돌려준다. */
    private List<Skipped> finish(String runId, Run run, Status finished) {
        runs.remove(runId);
        Map<String, Answered> used = new HashMap<>();
        for (String snapshotId : run.snapshotIds()) {
            Optional.ofNullable(answered.remove(snapshotId)).ifPresent(entry -> used.put(snapshotId, entry));
        }
        // 쓰인 칸이 하나도 없는 실행은 사용자가 채우기를 누르지 않은 것과 구별되지 않아 세지 않는다.
        if (finished != Status.COMPLETED || !run.written()) {
            return List.of();
        }
        return used.entrySet().stream()
            .map(entry -> Skipped.of(entry.getValue(), run.leftOut(entry.getKey())))
            .filter(skipped -> !skipped.timesBySignature().isEmpty())
            .toList();
    }

    /** 그 응답이 쓴 세대와 결정 버전의 정책에만 더한다. 그사이 확인, 다시 보기 붙임, 삭제가 있었으면 버린다. */
    private void count(Skipped skipped) {
        for (int attempt = 0; attempt < WRITE_ATTEMPTS; attempt++) {
            Optional<SitePolicy> policy = store.activePolicy(skipped.siteId())
                .filter(found -> found.generation() == skipped.generation())
                .filter(found -> found.version() == skipped.version());
            if (policy.isEmpty()) {
                return;
            }
            if (written(policy.get(), policy.get().skipped(skipped.timesBySignature()))) {
                return;
            }
        }
        log.warn("REVIEW_SKIP_COUNT_DROPPED attempts={}", WRITE_ATTEMPTS);
    }

    private boolean written(SitePolicy policy, SitePolicy next) {
        if (next.fields().equals(policy.fields())) {
            return true;
        }
        return store.replace(policy, next, Durability.ACKNOWLEDGED);
    }

    private void forget(Instant now) {
        answered.values().removeIf(entry -> !entry.at().plus(KEPT).isAfter(now));
        runs.values().removeIf(run -> !run.startedAt().plus(KEPT).isAfter(now));
    }

    private static void trim(Map<String, ?> entries) {
        Iterator<String> oldestFirst = entries.keySet().iterator();
        while (entries.size() > MAX_ENTRIES && oldestFirst.hasNext()) {
            oldestFirst.next();
            oldestFirst.remove();
        }
    }

    /**
     * 정책이 답한 응답 하나.
     *
     * @param approved 정책이 통과시킨 칸. 요청 안의 칸 식별자별 칸 서명
     * @param at 응답한 때
     */
    private record Answered(String siteId, long generation, long version, Map<String, String> approved, Instant at) {

        static Answered of(PolicyLookup lookup, Instant at) {
            Map<String, String> approved = lookup.decidedCandidateIds().stream()
                .filter(id -> lookup.decisionOf(id).orElseThrow().decision() == Decision.APPROVED)
                .collect(Collectors.toUnmodifiableMap(id -> id, id -> lookup.signatures().get(id)));
            return new Answered(lookup.site().siteId(), lookup.decisions().generation(),
                lookup.decisions().version(), approved, at);
        }
    }

    /** 응답 하나 안의 칸 하나. */
    private record FieldRef(String snapshotId, String candidateId) {
    }

    /**
     * 실행 하나가 지금까지 보고한 것.
     *
     * @param written 이 실행에서 쓰인 칸이 하나라도 있는지
     * @param states 정책이 통과시킨 칸의 상태. 보고가 여러 번 오면 quality의 실행 기록과 같은 규칙으로 합친다
     */
    private record Run(Instant startedAt, boolean written, Map<FieldRef, ClientState> states) {

        static Run started(Instant now) {
            return new Run(now, false, Map.of());
        }

        Run reported(Report report, Optional<Answered> answered) {
            boolean nextWritten = written || report.fields().values().stream().anyMatch(ClientState::written);
            Map<FieldRef, ClientState> next = new HashMap<>(states);
            answered.ifPresent(entry -> entry.approved().keySet().stream()
                .filter(report.fields()::containsKey)
                .forEach(candidateId -> next.merge(new FieldRef(report.snapshotId(), candidateId),
                    report.fields().get(candidateId), ClientState::merge)));
            return new Run(startedAt, nextWritten, Map.copyOf(next));
        }

        Set<String> snapshotIds() {
            return states.keySet().stream().map(FieldRef::snapshotId).collect(Collectors.toUnmodifiableSet());
        }

        /** 어느 보고에서도 시도되거나 쓰이지 않았고 마지막 사유가 검토에서 빠짐인 칸. */
        List<String> leftOut(String snapshotId) {
            return states.entrySet().stream()
                .filter(entry -> entry.getKey().snapshotId().equals(snapshotId))
                .filter(entry -> !entry.getValue().attempted() && !entry.getValue().written())
                .filter(entry -> entry.getValue().reason() == Reason.NOT_APPROVED)
                .map(entry -> entry.getKey().candidateId())
                .toList();
        }
    }

    /**
     * 정책에 더할 횟수.
     *
     * @param timesBySignature 칸 서명별로 이번 실행에서 빠진 칸 수
     */
    private record Skipped(String siteId, long generation, long version, Map<String, Integer> timesBySignature) {

        static Skipped of(Answered answered, List<String> candidateIds) {
            Map<String, Integer> times = new HashMap<>();
            candidateIds.forEach(id -> times.merge(answered.approved().get(id), 1, Integer::sum));
            return new Skipped(answered.siteId(), answered.generation(), answered.version(), Map.copyOf(times));
        }
    }
}
