package com.careerform.quality.service;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

import com.careerform.quality.QualityRegistry;
import com.careerform.quality.domain.QualityProjection;
import com.careerform.quality.domain.QualityRecord;
import com.careerform.quality.domain.QualityRecord.Group;
import com.careerform.quality.domain.QualityRecord.Kind;
import com.careerform.quality.QualityRegistry.Candidate;
import com.careerform.quality.domain.QualitySite;

public final class QualityCandidateGroups {
    private QualityCandidateGroups() { }

    public record Site(String id, List<QualityRecord> candidates) {
        public Site {
            candidates = List.copyOf(candidates);
        }
        public boolean completed(Instant now) {
            return actionable(candidates).stream()
                .allMatch(record -> candidate(record).statusAt(now) == QualityRegistry.Status.COMPLETED);
        }
        public Instant firstSeen() {
            return candidates.stream().map(record -> candidate(record).firstSeen()).min(Instant::compareTo).orElseThrow();
        }
    }

    public static String groupKey(QualityRecord record) {
        Group group = record.group();
        return group.environment() + "|" + (group.identity() == QualitySite.Status.POLICY ? group.site() : group.host());
    }

    public static List<Site> group(List<QualityRecord> records) {
        return records.stream().collect(Collectors.groupingBy(QualityCandidateGroups::groupKey)).entrySet().stream()
            .map(entry -> new Site("site_" + QualityProjection.digest(entry.getKey()), entry.getValue().stream()
                .sorted(Comparator.comparing((QualityRecord record) -> candidate(record).firstSeen())
                    .thenComparing(QualityRecord::id)).toList()))
            .sorted(Comparator.comparing(Site::firstSeen).thenComparing(Site::id)).toList();
    }

    public static List<Site> all(QualityRegistry registry) {
        List<QualityRecord> records = registry.workRecords();
        if (records.size() > 10000) { throw new IllegalArgumentException("Candidate grouping capacity exceeded"); }
        return group(records);
    }

    public static List<QualityRecord> selection(List<QualityRecord> records, Instant now) {
        return group(records).stream().flatMap(site -> actionable(site.candidates()).stream()
            .filter(record -> candidate(record).statusAt(now) != QualityRegistry.Status.COMPLETED)
            .sorted(Comparator.comparingInt((QualityRecord record) -> priority(candidate(record), now))
                .thenComparing(record -> candidate(record).firstSeen()).thenComparing(QualityRecord::id)).limit(1)).toList();
    }

    private static List<QualityRecord> actionable(List<QualityRecord> records) {
        List<QualityRecord> postings = records.stream().filter(record -> record.kind() == Kind.POSTING).toList();
        return postings.isEmpty() ? records : postings;
    }

    private static int priority(Candidate candidate, Instant now) {
        if (candidate.claimedAt(now)) { return 0; }
        if (candidate.statusAt(now) == QualityRegistry.Status.REQUESTED) { return 1; }
        return candidate.statusAt(now) == QualityRegistry.Status.DEFERRED ? 3 : 2;
    }

    private static Candidate candidate(QualityRecord record) { return (Candidate) record.payload(); }
}
