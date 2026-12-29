package com.careerform.evaluation.domain;

import java.util.List;

/**
 * 버튼·선택 결정 하나와 그 결정이 펼치는 칸의 연결. 결정을 맞히지 못하면 실제로는 칸이 펼쳐지지 않아 채울 수 없다.
 * {@code cells}는 {@code cellsCaseId} 사례의 칸 매핑 요청에서 {@code sectionId} 섹션에 속한 칸이다.
 * {@code cellsVisibleWithoutDecision}이 true면 결정 없이도 보이는 칸과 같은 구조의 칸이 하나 더 생기는 경우다(행 추가).
 */
public record DecisionGate(
    String decisionCaseId,
    int decisionOrder,
    String decisionId,
    String cellsCaseId,
    String sectionId,
    boolean cellsVisibleWithoutDecision,
    List<String> cells
) {

    public DecisionGate {
        cells = List.copyOf(cells);
    }
}
