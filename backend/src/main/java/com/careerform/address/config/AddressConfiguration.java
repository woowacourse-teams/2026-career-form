package com.careerform.address.config;

import java.time.Clock;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.careerform.address.service.AddressRateLimiter;

@Configuration(proxyBeanMethods = false)
public class AddressConfiguration {

    @Bean
    public AddressRateLimiter addressRateLimiter(
        @Value("${career-form.address.rate-limit.max-requests:30}") int maxRequests,
        @Value("${career-form.address.rate-limit.window:60s}") Duration window,
        @Value("${career-form.address.rate-limit.max-clients:10000}") int maxClients
    ) {
        return new AddressRateLimiter(maxRequests, window, maxClients, Clock.systemUTC());
    }
}
