package com.careerform.quality.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import java.util.Map;
import org.junit.jupiter.api.Test;

import com.careerform.quality.QualityCollectionService;
import com.careerform.quality.domain.QualityExecution;
import com.careerform.quality.exception.QualityAdmissionException;

class QualityReportsTest {
    @Test
    void rejectsFieldProgressWithoutASnapshotBeforeAdmission() {
        var report = new QualityCollectionService.Report("event", null,
            Map.of("field", new QualityExecution.ClientState(true, true, true, true, null)), QualityExecution.Status.COMPLETED);
        assertThatThrownBy(() -> QualityReports.validate(report)).isInstanceOf(QualityAdmissionException.class);
    }
}
