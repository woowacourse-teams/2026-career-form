package com.careerform.evaluation.dto.response;

import java.time.Instant;
import java.util.List;

/** 실행이 쓴 프롬프트 버전 하나. {@code names}는 그 버전으로 등록한 실행 이름(프롬프트 이름), 처음 쓴 순서다. */
public record PromptHistoryEntry(
    String digest,
    String provider,
    Instant firstUsedAt,
    List<String> names,
    int runs
) {
}
