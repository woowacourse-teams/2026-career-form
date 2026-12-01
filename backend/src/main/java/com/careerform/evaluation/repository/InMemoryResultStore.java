package com.careerform.evaluation.repository;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import com.careerform.evaluation.domain.CallResultRecord;

/** 테스트와 로컬 확인용 결과 저장소. */
public final class InMemoryResultStore implements ResultStore {

    private final List<CallResultRecord> records = new ArrayList<>();

    @Override
    public synchronized boolean append(CallResultRecord record) {
        boolean exists = records.stream().anyMatch(existing -> existing.runId().equals(record.runId())
            && existing.key().equals(record.key()));
        if (!exists) {
            records.add(record);
        }
        return !exists;
    }

    @Override
    public synchronized List<CallResultRecord> list(String runId) {
        return records.stream().filter(record -> record.runId().equals(runId)).toList();
    }

    @Override
    public synchronized long delete(Collection<String> runIds) {
        int before = records.size();
        records.removeIf(record -> runIds.contains(record.runId()));
        return before - records.size();
    }
}
