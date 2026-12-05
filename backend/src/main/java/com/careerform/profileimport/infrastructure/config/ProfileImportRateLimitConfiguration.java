package com.careerform.profileimport.infrastructure.config;

import java.time.Clock;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.careerform.address.service.AddressRateLimiter;

@Configuration(proxyBeanMethods = false)
public class ProfileImportRateLimitConfiguration {

    @Bean
    public ProfileImportRateLimit profileImportRateLimit(
        @Value("${career-form.profile-import.rate-limit.max-requests:10}") int maxRequests,
        @Value("${career-form.profile-import.rate-limit.window:60s}") Duration window,
        @Value("${career-form.profile-import.rate-limit.max-clients:10000}") int maxClients
    ) {
        return new ProfileImportRateLimit(new AddressRateLimiter(maxRequests, window, maxClients, Clock.systemUTC()));
    }
}
