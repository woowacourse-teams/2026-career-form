package com.careerform.quality.service;

import org.slf4j.LoggerFactory;

import lombok.RequiredArgsConstructor;

import com.careerform.quality.QualityCollectionService.RequestEvent;
import com.careerform.quality.QualityCollectionService;
import com.careerform.quality.QualityRegistry;
import com.careerform.quality.domain.QualityRecord.Kind;
import com.careerform.quality.domain.QualityRecord;
import com.careerform.quality.repository.QualityDirtySources;
import com.careerform.quality.repository.QualityStore;

/** 품질 기록을 저장하고 집계와 후보 등록 같은 파생 처리를 한다. 파생 처리 실패는 저장을 되돌리지 않는다. */
@RequiredArgsConstructor
public final class QualityRecordWriter {

    private final QualityStore store;
    private final QualityRollup rollup;
    private final QualityRegistry registry;
    private final QualityDirtySources dirty;

    public boolean insert(QualityRecord record) {
        boolean inserted = store.insert(record);
        if (inserted) { maintain(record); }
        return inserted;
    }

    public void maintain(QualityRecord record) {
        try {
            if (registry != null && record.kind() == Kind.REQUEST
                && ((RequestEvent) record.payload()).counts() != null && !record.group().structure().equals("UNKNOWN")) {
                registry.observe(record.group(), record.createdAt());
            }
            if (dirty != null) { dirty.mark(record); }
            else if (rollup != null) { rollup.observe(record); }
        } catch (RuntimeException exception) {
            LoggerFactory.getLogger(QualityCollectionService.class).warn("QUALITY_DERIVED_OBSERVATION_UNAVAILABLE");
        }
    }
}
