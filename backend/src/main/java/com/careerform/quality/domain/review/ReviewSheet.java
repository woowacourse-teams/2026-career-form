package com.careerform.quality.domain.review;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.careerform.formanalysis.generic.field.domain.sitepolicy.Decision;
import com.careerform.quality.domain.QualityDigest;

/**
 * 사이트 한 곳의 검토 장. 저장하지 않고, 읽어 둔 관측과 정책에서 그때 만든다.
 * 관측에서는 결정이 없는 후보 칸을, 정책에서는 다시 볼 칸을 뽑는다.
 *
 * @param policyVersion 이 장을 만들 때의 결정 버전. 정책이 없으면 0이다
 * @param decided 정책이 이미 정한 칸
 * @param rows 이번에 사람이 정할 줄
 */
public record ReviewSheet(ObservationSummary site, long policyVersion, List<PolicyField> decided, List<SheetRow> rows) {

    private static final long NO_POLICY = 0;
    private static final String SEPARATOR = "\u0002";

    public ReviewSheet {
        decided = List.copyOf(decided);
        rows = List.copyOf(rows);
    }

    public static ReviewSheet of(SiteObservation observation, Optional<SitePolicy> policy) {
        List<PolicyField> decided = policy.map(SitePolicy::fields).orElse(List.of());
        Set<String> decidedSignatures = decided.stream().map(PolicyField::signature).collect(Collectors.toSet());
        Map<String, Long> seen = new HashMap<>();
        observation.fields().forEach(field -> seen.put(field.signature(), field.seen()));
        Stream<SheetRow> candidates = observation.fields().stream()
            .filter(ObservedField::candidate)
            .filter(field -> !decidedSignatures.contains(field.signature()))
            .map(SheetRow::candidate);
        Stream<SheetRow> reviews = decided.stream()
            .filter(PolicyField::review)
            .map(field -> SheetRow.review(field, seen.getOrDefault(field.signature(), 0L)));
        return new ReviewSheet(ObservationSummary.from(observation),
            policy.map(SitePolicy::version).orElse(NO_POLICY), decided, Stream.concat(candidates, reviews).toList());
    }

    /** 요청이 충분히 쌓였고 사람이 정할 줄이 하나라도 있어야 검토를 기다리는 장이다. */
    public boolean waiting() {
        return site.ripe() && !rows.isEmpty();
    }

    /**
     * 장의 내용을 줄인 해시. 사이트 세대, 결정 버전, 줄마다 칸 서명과 칸 이름과 답이 들어간다.
     * 요청 수와 날짜는 넣지 않아, 요청이 계속 오는 사이트도 내용이 그대로면 확인할 수 있다.
     */
    public String revision() {
        List<String> parts = new ArrayList<>();
        parts.add(Long.toString(site.generation()));
        parts.add(Long.toString(policyVersion));
        rows.stream()
            .sorted(Comparator.comparing(SheetRow::signature))
            .forEach(row -> parts.addAll(row.revisionParts()));
        return QualityDigest.of(String.join(SEPARATOR, parts));
    }

    /** 체크를 두거나 풀 수 있는 줄. 섹션별로 처음 나온 차례대로 묶는다. */
    public List<SheetSection> sections() {
        Map<Place, List<SheetRow>> grouped = new LinkedHashMap<>();
        checkable().forEach(row -> grouped.computeIfAbsent(Place.of(row), place -> new ArrayList<>()).add(row));
        return grouped.entrySet().stream()
            .map(entry -> new SheetSection(entry.getKey().category(), entry.getKey().sectionName(), entry.getValue()))
            .toList();
    }

    public List<SheetRow> checkable() {
        return rows.stream().filter(row -> !row.unfilled()).toList();
    }

    public List<SheetRow> unfilled() {
        return rows.stream().filter(SheetRow::unfilled).toList();
    }

    public Set<String> checkableSignatures() {
        return checkable().stream().map(SheetRow::signature).collect(Collectors.toSet());
    }

    /** 같은 섹션에 이름이 같은 칸이 더 있는지. 검토자가 두 칸을 헷갈리지 않게 표시한다. */
    public boolean sameName(SheetRow row) {
        return others(row).anyMatch(other -> other.name().equals(row.name()));
    }

    /** 같은 섹션에 같은 답이 나가는 칸이 더 있는지. */
    public boolean sameAnswer(SheetRow row) {
        return others(row).anyMatch(other -> other.answer().equals(row.shownAnswer()));
    }

    /**
     * 확인한 뒤의 정책 칸 전체. 앞서 정한 칸은 그대로 두고, 다시 볼 칸은 체크에 따라 그대로 통과시키거나 빼고,
     * 새 후보 칸은 통과, 뺌, 채우지 않음으로 더한다.
     */
    public List<PolicyField> decide(Set<String> excluded) {
        Stream<PolicyField> kept = decided.stream().map(field -> reviewed(field, excluded));
        Stream<PolicyField> added = rows.stream()
            .filter(row -> !row.review())
            .map(row -> row.decided(excluded.contains(row.signature())));
        return Stream.concat(kept, added).toList();
    }

    private static PolicyField reviewed(PolicyField field, Set<String> excluded) {
        if (!field.review()) {
            return field;
        }
        if (excluded.contains(field.signature())) {
            return field.excludedAfterReview();
        }
        return field.keptAfterReview();
    }

    /** 같은 섹션에서 답이 나가는 다른 칸. 장에 나온 줄과 이미 통과시킨 칸을 함께 본다. */
    private Stream<Answered> others(SheetRow row) {
        Stream<Answered> onSheet = checkable().stream().map(Answered::from);
        Stream<Answered> approved = decided.stream()
            .filter(field -> field.decision() == Decision.APPROVED)
            .filter(field -> !field.review())
            .map(Answered::from);
        Place place = Place.of(row);
        return Stream.concat(onSheet, approved)
            .filter(other -> other.place().equals(place))
            .filter(other -> !other.signature().equals(row.signature()));
    }

    private record Place(String category, String sectionName) {

        private static Place of(SheetRow row) {
            return new Place(row.category(), row.sectionName());
        }
    }

    private record Answered(String signature, Place place, String name, ReviewAnswer answer) {

        private static Answered from(SheetRow row) {
            return new Answered(row.signature(), Place.of(row), row.name(), row.shownAnswer());
        }

        private static Answered from(PolicyField field) {
            return new Answered(field.signature(), new Place(field.category(), field.sectionName()), field.name(),
                field.shownAnswer());
        }
    }
}
