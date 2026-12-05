package com.careerform.formanalysis.application.port.routing;

import com.careerform.formanalysis.application.routing.RouteKind;

@FunctionalInterface
public interface AnalysisRouteObserver {

    void selected(Decision decision);

    enum Operation {
        PREPARATION,
        FIELDS,
        INTERACTION
    }

    record Decision(Operation operation, RouteKind kind, boolean greeting, String companyKey, Long policyVersion) {
        public static Decision of(
            Operation operation,
            RouteKind kind,
            boolean greeting,
            String companyKey,
            Long policyVersion
        ) {
            return new Decision(operation, kind, greeting, companyKey, policyVersion);
        }
    }
}
