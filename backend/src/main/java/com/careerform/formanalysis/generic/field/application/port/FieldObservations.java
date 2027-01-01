package com.careerform.formanalysis.generic.field.application.port;

/** 칸 매칭이 끝난 요청을 받아 사이트별로 모은다. 응답을 늦추지 않도록 구현은 받아 두기만 하고 기다리지 않는다. */
public interface FieldObservations {

    void handOff(Exchange exchange);
}
