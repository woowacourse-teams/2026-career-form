package com.careerform.formanalysis.policy.infrastructure.config;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.convert.ConfigurableTypeInformationMapper;
import org.springframework.data.convert.SimpleTypeInformationMapper;
import org.springframework.data.mongodb.core.convert.DefaultMongoTypeMapper;
import org.springframework.data.mongodb.core.convert.MappingMongoConverter;

import com.careerform.formanalysis.common.domain.binding.ButtonOptionBinding;
import com.careerform.formanalysis.common.domain.binding.DerivedBinding;
import com.careerform.formanalysis.common.domain.binding.DirectBinding;
import com.careerform.formanalysis.common.domain.binding.LookupBinding;
import com.careerform.formanalysis.policy.infrastructure.mongo.FormAnalysisCompanyDocument;
import com.careerform.formanalysis.policy.infrastructure.mongo.FormAnalysisPolicyDocument;

@Configuration(proxyBeanMethods = false)
public class MongoPolicyMappingConfiguration {

    /**
     * 정책 문서에 이미 저장된 {@code _class} 이름. 클래스를 옮겨도 이 이름으로 읽고 같은 이름으로 쓴다.
     * 데이터를 고치지 않고 패키지를 바꾸기 위한 것이므로 값은 바꾸지 않는다.
     */
    static final Map<Class<?>, String> STORED_TYPE_ALIASES = storedTypeAliases();

    @Bean
    public static BeanPostProcessor preserveLiteralPolicyOptionKeys() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessBeforeInitialization(Object bean, String beanName) {
                if (bean instanceof MappingMongoConverter converter) {
                    // MongoDB 8 supports literal decimal labels such as "4.30" as map keys.
                    converter.preserveMapKeys(true);
                    converter.setTypeMapper(new DefaultMongoTypeMapper(DefaultMongoTypeMapper.DEFAULT_TYPE_KEY,
                        List.of(new ConfigurableTypeInformationMapper(STORED_TYPE_ALIASES),
                            new SimpleTypeInformationMapper())));
                }
                return bean;
            }
        };
    }

    private static Map<Class<?>, String> storedTypeAliases() {
        String binding = "com.careerform.formanalysis.application.port.FieldMappingResolver$";
        String document = "com.careerform.formanalysis.infrastructure.persistence.mongo.";
        Map<Class<?>, String> aliases = new LinkedHashMap<>();
        aliases.put(DirectBinding.class, binding + "DirectBinding");
        aliases.put(DerivedBinding.class, binding + "DerivedBinding");
        aliases.put(LookupBinding.class, binding + "LookupBinding");
        aliases.put(ButtonOptionBinding.class, binding + "ButtonOptionBinding");
        aliases.put(FormAnalysisCompanyDocument.class, document + "FormAnalysisCompanyDocument");
        aliases.put(FormAnalysisPolicyDocument.class, document + "FormAnalysisPolicyDocument");
        return Map.copyOf(aliases);
    }
}
