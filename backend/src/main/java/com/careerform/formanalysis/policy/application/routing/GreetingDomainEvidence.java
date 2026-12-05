package com.careerform.formanalysis.policy.application.routing;

public interface GreetingDomainEvidence {
    Decision classify(String host, String pathPattern);

    enum Decision {
        POSITIVE,
        NO_POSITIVE_EVIDENCE,
        RETRYABLE_FAILURE
    }
}
