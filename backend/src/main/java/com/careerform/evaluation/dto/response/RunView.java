package com.careerform.evaluation.dto.response;

import com.careerform.evaluation.domain.EvaluationRun;
import com.careerform.evaluation.domain.RunReport;

public record RunView(EvaluationRun run, RunReport report) {
}
