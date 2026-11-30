package com.careerform.evaluation.dto;

import com.careerform.evaluation.run.EvaluationRun;
import com.careerform.evaluation.run.RunReport;

public record RunView(EvaluationRun run, RunReport report) {
}
