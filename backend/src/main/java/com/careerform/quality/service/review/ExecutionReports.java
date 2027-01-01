package com.careerform.quality.service.review;

import java.util.List;

import lombok.RequiredArgsConstructor;

import com.careerform.quality.QualityCollectionService.Report;
import com.careerform.quality.service.QualityAsyncService;

/**
 * 확장이 보낸 실행 결과 보고를 받는다. quality의 보고 처리가 실행 토큰과 보고 내용을 받아들인 뒤에만
 * 실행 대응표에 알린다.
 */
@RequiredArgsConstructor
public final class ExecutionReports {

    private final QualityAsyncService qualityAsyncService;
    private final ExecutionLedger ledger;

    public void report(String runId, String token, List<Report> reports) {
        qualityAsyncService.reportBatch(runId, token, reports);
        // quality의 처리는 등록된 스냅숏을 기다리는데 범용 칸 매칭의 스냅숏은 등록되지 않는다.
        // 그래서 `이 칸만 빠진 횟수`는 그 처리와 따로, 보고를 받은 자리에서 바로 모은다.
        ledger.reported(runId, reports);
    }
}
