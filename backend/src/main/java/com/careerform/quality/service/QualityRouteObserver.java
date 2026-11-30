package com.careerform.quality.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.careerform.formanalysis.application.port.AnalysisRouteObserver;
import com.careerform.quality.domain.QualityScope;

@Component
@ConditionalOnProperty(prefix = "career-form.quality", name = "enabled", havingValue = "true")
public final class QualityRouteObserver implements AnalysisRouteObserver {

    @Override
    public void selected(Decision decision) {
        QualityScope.record(decision);
    }
}
