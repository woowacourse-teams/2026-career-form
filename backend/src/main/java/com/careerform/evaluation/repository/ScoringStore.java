package com.careerform.evaluation.repository;

import java.util.Collection;
import java.util.List;

import com.careerform.evaluation.domain.Scoring;

/** 재채점 이력 저장소. 추가하고, 기록 삭제 때만 실행 단위로 지운다. */
public interface ScoringStore {

    public void append(Scoring scoring);

    public List<Scoring> list(String runId);

    /** 고른 실행의 재채점 이력을 지운다. 지운 수. */
    public long delete(Collection<String> runIds);
}
