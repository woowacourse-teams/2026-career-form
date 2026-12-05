package com.careerform.formanalysis;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider;
import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider.NotRegistered;

@TestConfiguration(proxyBeanMethods = false)
public class NotRegisteredPolicyConfiguration {

    @Bean
    @Primary
    CompanyFormPolicyProvider notRegisteredCompanyFormPolicyProvider() {
        return (host, path) -> new NotRegistered();
    }
}
