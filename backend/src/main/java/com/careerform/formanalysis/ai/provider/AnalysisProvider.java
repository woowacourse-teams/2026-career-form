package com.careerform.formanalysis.ai.provider;

import java.util.Optional;

import com.careerform.formanalysis.generic.field.application.port.FieldAnalyzer;
import com.careerform.formanalysis.generic.interaction.application.port.InteractionAnalyzer;
import com.careerform.formanalysis.generic.section.application.port.SectionAnalyzer;

/**
 * 분석 공급자 하나가 제공하는 분석 구현 묶음. 새 모델은 이 인터페이스를 구현한 빈 하나와 설정값으로 추가한다.
 * 제공하지 않는 분석은 비워 둔다.
 */
public interface AnalysisProvider {

    /** 공급자 이름(예: jev). 설정에 적는 이름이자 등록부의 키다. */
    String provider();

    default Optional<SectionAnalyzer> section() {
        return Optional.empty();
    }

    default Optional<FieldAnalyzer> field() {
        return Optional.empty();
    }

    default Optional<InteractionAnalyzer> interaction() {
        return Optional.empty();
    }
}
