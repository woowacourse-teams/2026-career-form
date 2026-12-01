package com.careerform.quality.dto.request;

import java.util.List;
import java.util.Map;

import com.careerform.quality.exception.QualityAdmissionException;
import com.careerform.quality.QualityCollectionService;
import com.careerform.quality.QualityCollectionService.Report;
import com.careerform.quality.domain.QualityExecution;
import com.careerform.quality.domain.QualityExecution.ClientState;
import com.careerform.quality.domain.QualityExecution.Status;
import com.careerform.quality.service.QualityReports;

public record QualityReportRequest(
    String eventId,
    String snapshotId,
    Map<String, ClientState> fields,
    Status finished,
    Map<String, String> identities,
    List<Report> reports
) {
    public List<Report> entries() {
        if (reports != null) {
            if (eventId != null || snapshotId != null || fields != null || finished != null || identities != null) {
                throw new QualityAdmissionException(400);
            }
            QualityReports.validateBatch(reports);
            return List.copyOf(reports);
        }
        if (fields == null) { throw new QualityAdmissionException(400); }
        return List.of(Report.of(eventId, snapshotId, fields, finished, identities));
    }

    @Override public String toString() { return "QualityReportRequest[redacted]"; }
}
