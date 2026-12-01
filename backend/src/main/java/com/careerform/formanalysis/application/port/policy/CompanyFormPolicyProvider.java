package com.careerform.formanalysis.application.port.policy;

import java.util.Objects;

import com.careerform.formanalysis.domain.companypolicy.CompanyFormPolicy;

public interface CompanyFormPolicyProvider {

    public LookupResult find(String host, String pathPattern);

    public sealed interface LookupResult permits NotRegistered, RegisteredPathMismatch, Available, Unavailable {
    }

    public record NotRegistered() implements LookupResult {
    }

    /** Registered host outside its policy paths; shared platform lookup must be skipped. */
    public record RegisteredPathMismatch(String registeredHost) implements LookupResult {
    }

    public record Available(CompanyFormPolicy policy) implements LookupResult {

        public Available {
            Objects.requireNonNull(policy);
        }
    }

    public record Unavailable() implements LookupResult {
        public static Unavailable of() {
            return new Unavailable();
        }
    }
}
