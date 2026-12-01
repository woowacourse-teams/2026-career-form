package com.careerform.evaluation.repository;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import com.careerform.evaluation.domain.Scoring;

/** 테스트와 로컬 확인용 재채점 이력 저장소. */
public final class InMemoryScoringStore implements ScoringStore {

    private final List<Scoring> scorings = new ArrayList<>();

    @Override
    public synchronized void append(Scoring scoring) {
        scorings.add(scoring);
    }

    @Override
    public synchronized List<Scoring> list(String runId) {
        return scorings.stream().filter(scoring -> scoring.runId().equals(runId)).toList();
    }

    @Override
    public synchronized long delete(Collection<String> runIds) {
        int before = scorings.size();
        scorings.removeIf(scoring -> runIds.contains(scoring.runId()));
        return before - scorings.size();
    }
}
