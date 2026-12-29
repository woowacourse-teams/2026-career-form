package com.careerform.formanalysis.policy.infrastructure.mongo.factory;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.careerform.formanalysis.policy.infrastructure.mongo.factory.GreetingCompanyFormPolicyFactory;
import com.careerform.formanalysis.policy.domain.GreetingFormFingerprint;
import com.careerform.formanalysis.common.domain.binding.DerivedBinding;
import com.careerform.formanalysis.common.domain.binding.DerivedRecipe;
import com.careerform.formanalysis.common.domain.binding.DirectBinding;
import com.careerform.formanalysis.policy.infrastructure.mongo.FormAnalysisPolicyDocument;

class GreetingCompanyFormPolicyFactoryTest {

    @Test
    void storesOneSharedPolicyWithExactNameAndPhoneRules() {
        FormAnalysisPolicyDocument document = GreetingCompanyFormPolicyFactory.create();

        assertThat(document.companyKey()).isEqualTo("greeting");
        assertThat(document.version()).isEqualTo(9);
        assertThat(document.preparationFingerprint().noActionPreparation()).isTrue();
        assertThat(document.actionRules()).isEmpty();
        assertThat(document.fieldRules()).extracting(rule -> rule.structuralName())
            .contains(GreetingFormFingerprint.NAME, GreetingFormFingerprint.PHONE);
        assertThat(document.fieldRules()).filteredOn(rule -> GreetingFormFingerprint.NAME.equals(rule.structuralName()))
            .extracting(rule -> rule.valueBinding()).containsExactly(new DerivedBinding(DerivedRecipe.KOREAN_FULL_NAME));
        assertThat(document.fieldRules()).filteredOn(rule -> GreetingFormFingerprint.PHONE.equals(rule.structuralName()))
            .extracting(rule -> rule.valueBinding()).containsExactly(new DirectBinding("contact.contact.phoneNumber"));
        assertThat(document.fieldRules()).filteredOn(rule -> "basicInformation.englishName".equals(rule.structuralName()))
            .extracting(rule -> rule.valueBinding()).containsExactly(new DerivedBinding(DerivedRecipe.ENGLISH_FULL_NAME_GIVEN_FIRST));
    }
}
