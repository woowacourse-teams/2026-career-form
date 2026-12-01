package com.careerform.quality.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.careerform.quality.QualityCollectionService;
import com.careerform.quality.QualityDailyAggregate;
import com.careerform.quality.QualityRegistry;
import com.careerform.quality.domain.QualityMetrics;
import com.careerform.quality.domain.QualityRecord;
import com.careerform.quality.repository.QualityStore;

class QualityRepairTest {
    @Test
    void limitsOneRepairPassAndResumesTheUnfinishedSourceRange() {
        var now = Instant.parse("2030-01-02T00:00:00Z");
        var group = new QualityRecord.Group("test", "synthetic.test", "shape", "GENERIC", "v1");
        var originals = java.util.stream.IntStream.range(0, 17).mapToObj(index -> new QualityRecord("source_" + index,
            QualityRecord.Kind.REQUEST, group, 0, now, now.plusSeconds(86400),
            new QualityCollectionService.RequestEvent("FIELDS", 200, 1, null, List.of()))).toList();
        var store = mock(QualityStore.class);
        var maximumLoaded = new java.util.concurrent.atomic.AtomicInteger();
        when(store.list(any(), any())).thenAnswer(call -> {
            QualityStore.Query query = call.getArgument(0);
            var values = query.kind() == QualityRecord.Kind.REQUEST
                ? originals.stream().skip(query.offset()).limit(query.limit()).toList() : List.<QualityRecord>of();
            maximumLoaded.accumulateAndGet(values.size(), Math::max);
            return values;
        });
        var repair = new QualityRepair(store, mock(QualityRegistry.class), mock(QualityRollup.class),
            Clock.fixed(now, ZoneOffset.UTC), "test");
        assertThat(repair.repair().observed()).isEqualTo(16);
        assertThat(repair.repair().observed()).isEqualTo(1);
        assertThat(maximumLoaded.get()).isEqualTo(1);
    }

    @Test
    void repairsDerivedRecordsWithoutResettingOriginalWaitingTime() {
        var now = Instant.parse("2030-01-02T00:00:00Z");
        var created = now.minusSeconds(86400);
        var records = new java.util.HashMap<String, QualityRecord>();
        var store = mock(QualityStore.class);
        when(store.find(any(), any())).thenAnswer(call -> Optional.ofNullable(records.get(call.getArgument(0))));
        when(store.insert(any())).thenAnswer(call -> { QualityRecord record = call.getArgument(0); return records.putIfAbsent(record.id(), record) == null; });
        when(store.replace(any(), any())).thenAnswer(call -> { QualityRecord before = call.getArgument(0); return records.replace(before.id(), before, call.getArgument(1)); });
        var group = new QualityRecord.Group("test", "site.test", "shape", "GENERIC", "v1");
        var source = new QualityRecord("request", QualityRecord.Kind.REQUEST, group, 0, created, now.plusSeconds(29 * 86400),
            new QualityCollectionService.RequestEvent("FIELDS", 200, 50, new QualityMetrics.Counts(1, 1, 0, 0, 0, 0), List.of()));
        when(store.list(any(), any())).thenAnswer(call -> {
            QualityStore.Query query = call.getArgument(0);
            return query.kind() == QualityRecord.Kind.REQUEST && query.offset() == 0 ? List.of(source) : List.of();
        });
        var clock = Clock.fixed(now, ZoneOffset.UTC);
        var registry = new QualityRegistry(store, clock, "test");
        var repair = new QualityRepair(store, registry, new QualityRollup(store, registry, clock), clock, "test");
        assertThat(repair.repair().failed()).isZero();
        assertThat(records.values().stream().filter(record -> record.kind() == QualityRecord.Kind.CANDIDATE)).singleElement()
            .satisfies(record -> assertThat(((QualityRegistry.Candidate) record.payload()).firstSeen()).isEqualTo(created));
        repair.repair();
        assertThat(records.values().stream().filter(record -> record.kind() == QualityRecord.Kind.AGGREGATE)).singleElement()
            .satisfies(record -> assertThat(((QualityDailyAggregate) record.payload()).requests()).isEqualTo(1));
    }
}
