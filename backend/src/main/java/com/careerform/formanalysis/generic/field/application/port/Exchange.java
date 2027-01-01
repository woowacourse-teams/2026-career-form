package com.careerform.formanalysis.generic.field.application.port;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.generic.field.api.dto.response.GenericFieldsResponse.Field;
import com.careerform.formanalysis.generic.field.domain.FieldMapping;

/**
 * 칸 매칭 요청 하나가 끝난 결과. 응답을 만든 뒤 관측 기록에 넘긴다.
 *
 * @param lookup 이 요청이 읽은 정책과 칸 서명
 * @param aiSlot 보정하기 전의 답. 구조 규칙이 먼저 정한 답이 있으면 그 답이다. 칸 식별자별
 * @param fields 응답에 나간 칸
 * @param completeSections 주 공급자가 물은 질문에 모두 답한 섹션의 식별자
 * @param callFailed 응답을 만들 때 공급자 호출이 하나라도 실패했는지
 * @param reask 정책을 보지 않고 요청 전체를 AI에 다시 묻는 길. 감시 차례인 요청에서 응답을 보낸 뒤에만 부른다
 */
public record Exchange(
    PolicyLookup lookup,
    GenericFieldsRequest request,
    Map<String, FieldMapping> aiSlot,
    List<Field> fields,
    Set<String> completeSections,
    boolean callFailed,
    Supplier<Reasked> reask
) {

    public Exchange {
        aiSlot = Map.copyOf(aiSlot);
        fields = List.copyOf(fields);
        completeSections = Set.copyOf(completeSections);
    }
}
