package com.careerform.formanalysis.common.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.careerform.formanalysis.common.domain.FieldInteractionPolicy;
import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.common.domain.SectionCategories;

/** 여러 기능이 같이 쓰는 도메인 객체를 빈으로 등록한다. 도메인 클래스는 스프링을 모른다. */
@Configuration(proxyBeanMethods = false)
public class FormAnalysisDomainConfiguration {

    @Bean
    public ProfileFields profileFields() {
        return new ProfileFields();
    }

    @Bean
    public SectionCategories sectionCategories(ProfileFields fields) {
        return new SectionCategories(fields);
    }

    @Bean
    public FieldInteractionPolicy fieldInteractionPolicy() {
        return new FieldInteractionPolicy();
    }
}
