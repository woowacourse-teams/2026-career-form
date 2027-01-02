package com.careerform.quality.domain.review;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * 사이트 한 곳에서 칸 매칭 요청이 올 때마다 쌓는 집계. 자동으로 지우지 않고 사람이 지우면 보관한다.
 *
 * @param id `siteId:세대`
 * @param docVersion 쓸 때마다 1씩 오르는 문서 버전. 읽은 버전이 그대로일 때만 바꿔 쓴다
 * @param archivedAt 보관한 때. 없으면 모으는 중이다
 * @param days 요청이 온 서로 다른 날짜(한국 시간) 수
 * @param candidates 후보 칸의 서명. 검토 대기를 셀 때 칸 전체를 읽지 않으려고 따로 둔다
 * @param notified 검토 대기를 알렸을 때의 표시
 * @param archivedFields 결정이 풀려 처음부터 다시 모으는 칸의 지난 관측
 */
@Document("quality_review_observations")
public record SiteObservation(
    @Id String id,
    String siteId,
    String host,
    long generation,
    long docVersion,
    Instant archivedAt,
    long requests,
    int days,
    String lastRequestedOn,
    List<ObservedField> fields,
    List<String> candidates,
    NotifiedMark notified,
    List<ObservedField> archivedFields
) {

    /** 사이트 하나에 모으는 칸의 상한. 문서 하나가 약 500KB를 넘지 않게 한다. */
    public static final int MAX_FIELDS = 1_000;

    public SiteObservation {
        Objects.requireNonNull(id);
        Objects.requireNonNull(siteId);
        Objects.requireNonNull(host);
        fields = fields == null ? List.of() : List.copyOf(fields);
        candidates = candidates == null ? List.of() : List.copyOf(candidates);
        archivedFields = archivedFields == null ? List.of() : List.copyOf(archivedFields);
    }

    public static String idOf(String siteId, long generation) {
        return siteId + ":" + generation;
    }

    /** 아직 아무것도 쌓이지 않은 새 세대의 관측. */
    public static SiteObservation start(String siteId, String host, long generation) {
        return new SiteObservation(idOf(siteId, generation), siteId, host, generation, 0, null, 0, 0, null,
            List.of(), List.of(), null, List.of());
    }

    /**
     * 요청 하나를 더한 관측. 요청 수와 날짜를 세고, 본 칸마다 횟수와 답을 더한다.
     * 칸이 상한에 닿으면 처음 보는 칸은 더하지 않는다.
     */
    public SiteObservation observed(String today, List<Sighting> sightings) {
        Map<String, ObservedField> bySignature = new LinkedHashMap<>();
        fields.forEach(field -> bySignature.put(field.signature(), field));
        for (Sighting sighting : sightings) {
            merged(bySignature.get(sighting.signature()), sighting, bySignature.size())
                .ifPresent(field -> bySignature.put(field.signature(), field));
        }
        List<ObservedField> nextFields = List.copyOf(bySignature.values());
        List<String> nextCandidates = nextFields.stream()
            .filter(ObservedField::candidate)
            .map(ObservedField::signature)
            .toList();
        int nextDays = today.equals(lastRequestedOn) ? days : days + 1;
        return new SiteObservation(id, siteId, host, generation, docVersion + 1, archivedAt, requests + 1, nextDays,
            today, nextFields, nextCandidates, notified, archivedFields);
    }

    /**
     * 고른 칸의 지금까지 관측을 보관으로 옮긴 관측. 채우지 않는 칸의 결정이 풀릴 때 쓴다.
     * 옛 무응답 기록이 남으면 그 칸이 곧바로 다시 채우지 않는 칸 후보가 되므로 처음부터 다시 모으게 한다.
     */
    public SiteObservation fieldsArchived(Set<String> signatures) {
        List<ObservedField> kept = fields.stream().filter(field -> !signatures.contains(field.signature())).toList();
        List<ObservedField> moved = fields.stream().filter(field -> signatures.contains(field.signature())).toList();
        List<ObservedField> nextArchived = new ArrayList<>(archivedFields);
        nextArchived.addAll(moved);
        List<String> nextCandidates = candidates.stream().filter(signature -> !signatures.contains(signature)).toList();
        return next(archivedAt, kept, nextCandidates, notified, nextArchived);
    }

    /** 고른 칸 가운데 아직 보관으로 옮기지 않은 관측이 있는지. */
    public boolean observes(Set<String> signatures) {
        return fields.stream().anyMatch(field -> signatures.contains(field.signature()));
    }

    public SiteObservation archived(Instant now) {
        return next(now, fields, candidates, notified, archivedFields);
    }

    public SiteObservation marked(NotifiedMark mark) {
        return next(archivedAt, fields, candidates, mark, archivedFields);
    }

    /** 요청 수와 날짜는 그대로인 다음 문서. 쓸 때마다 문서 버전이 1 오른다. */
    private SiteObservation next(
        Instant nextArchivedAt,
        List<ObservedField> nextFields,
        List<String> nextCandidates,
        NotifiedMark nextNotified,
        List<ObservedField> nextArchivedFields
    ) {
        return new SiteObservation(id, siteId, host, generation, docVersion + 1, nextArchivedAt, requests, days,
            lastRequestedOn, nextFields, nextCandidates, nextNotified, nextArchivedFields);
    }

    /** 이미 모으던 칸이면 횟수를 더하고, 처음 보는 칸이면 상한 안에서만 새로 만든다. */
    private static Optional<ObservedField> merged(ObservedField known, Sighting sighting, int size) {
        if (known != null) {
            return Optional.of(known.seenAgain(sighting));
        }
        if (size >= MAX_FIELDS) {
            return Optional.empty();
        }
        return Optional.of(ObservedField.first(sighting));
    }
}
