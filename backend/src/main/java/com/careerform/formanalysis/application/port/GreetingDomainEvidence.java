package com.careerform.formanalysis.application.port;

public interface GreetingDomainEvidence {
    public Decision classify(String host, String pathPattern);

    public enum Decision {
        POSITIVE,
        NO_POSITIVE_EVIDENCE,
        RETRYABLE_FAILURE
    }
}
