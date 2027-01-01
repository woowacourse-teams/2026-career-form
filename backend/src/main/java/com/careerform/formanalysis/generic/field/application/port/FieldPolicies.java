package com.careerform.formanalysis.generic.field.application.port;

import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest;

/** 사람이 확인한 사이트 정책을 읽는다. 요청 경로에서 부르므로 구현은 저장소를 기다리지 않는다. */
public interface FieldPolicies {

    PolicyLookup lookUp(GenericFieldsRequest request);
}
