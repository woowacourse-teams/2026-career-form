package com.careerform.formanalysis.policy.infrastructure.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.careerform.formanalysis.policy.infrastructure.dns.GreetingDnsEvidence;

@Configuration(proxyBeanMethods = false)
public class GreetingDnsConfiguration {

    @Bean
    public GreetingDnsEvidence greetingDnsEvidence(
        @Value("${careerform.greeting.dns-provider-url:dns://1.1.1.1 dns://8.8.8.8}") String dnsProviderUrl
    ) {
        return new GreetingDnsEvidence(GreetingDnsEvidence.dnsLookup(dnsProviderUrl));
    }
}
