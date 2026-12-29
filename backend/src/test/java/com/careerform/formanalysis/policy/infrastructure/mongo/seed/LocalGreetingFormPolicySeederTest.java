package com.careerform.formanalysis.policy.infrastructure.mongo.seed;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.careerform.formanalysis.policy.infrastructure.mongo.seed.LocalGreetingFormPolicySeeder;
import com.careerform.formanalysis.policy.infrastructure.mongo.FormAnalysisPolicyDocument;
import com.careerform.formanalysis.policy.infrastructure.mongo.FormAnalysisPolicyMongoRepository;

class LocalGreetingFormPolicySeederTest {

    @Test
    void storesOneSharedPolicyWithoutACompanyHostRow() {
        var policies = mock(FormAnalysisPolicyMongoRepository.class);
        var document = ArgumentCaptor.forClass(FormAnalysisPolicyDocument.class);

        new LocalGreetingFormPolicySeeder(null, policies).run(null);

        verify(policies).insert(document.capture());
        assertThat(document.getValue().companyKey()).isEqualTo("greeting");
        assertThat(document.getValue().version()).isEqualTo(9);
    }
}
