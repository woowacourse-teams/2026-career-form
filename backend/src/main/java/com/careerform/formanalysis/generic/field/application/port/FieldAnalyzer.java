package com.careerform.formanalysis.generic.field.application.port;

import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.generic.field.domain.FieldMappings;

/** 범용 칸 분석. 칸마다 프로필 항목과 모델 확신도를 답한다. 구현은 모델별로 둔다. */
public interface FieldAnalyzer {

    FieldMappings resolve(GenericFieldsRequest request);
}
