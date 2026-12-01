package com.careerform.formanalysis.application.port.routing;

import com.careerform.formanalysis.application.routing.RouteKind;

@FunctionalInterface
public interface AnalysisRouteObserver {

    public void selected(Decision decision);

    public enum Operation {
        PREPARATION,
        FIELDS,
        INTERACTION
    }

    public record Decision(Operation operation, RouteKind kind, boolean greeting, String companyKey, Long policyVersion) {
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
