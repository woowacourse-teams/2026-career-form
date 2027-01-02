package com.careerform.formanalysis.generic.field.application.port;

import java.util.Set;

import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.generic.field.domain.FieldMappings;

/** 범용 칸 분석. 칸마다 프로필 항목과 모델 확신도를 답한다. 구현은 모델별로 둔다. */
public interface FieldAnalyzer {

    FieldMappings resolve(GenericFieldsRequest request);

    /**
     * 이미 답이 정해진 칸은 묻지 않고 나머지만 묻는다. 정해진 칸도 같은 섹션의 다른 칸을 판단하는 문맥으로는 보낸다.
     * 가려 묻지 못하는 구현은 전체를 묻는다.
     */
    default FieldMappings resolveUndecided(GenericFieldsRequest request, Set<String> decidedCandidateIds) {
        return resolve(request);
    }
}
