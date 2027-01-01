package com.careerform.formanalysis.generic.field.application.port;

import java.util.Map;
import java.util.Set;

import com.careerform.formanalysis.generic.field.domain.FieldMapping;

/**
 * 정책을 보지 않고 요청 전체를 AI에 다시 물어 만든 답. 감시가 정책과 견주는 데만 쓰고 응답과 관측에는 쓰지 않는다.
 *
 * @param aiSlot 보정하기 전의 답. 구조 규칙이 먼저 정한 답이 있으면 그 답이다. 칸 식별자별
 * @param completeSections 주 공급자가 물은 질문에 모두 답한 섹션의 식별자
 * @param modelCalls 다시 물으면서 공급자에 보낸 호출 수
 */
public record Reasked(Map<String, FieldMapping> aiSlot, Set<String> completeSections, int modelCalls) {

    public Reasked {
        aiSlot = Map.copyOf(aiSlot);
        completeSections = Set.copyOf(completeSections);
    }
}
