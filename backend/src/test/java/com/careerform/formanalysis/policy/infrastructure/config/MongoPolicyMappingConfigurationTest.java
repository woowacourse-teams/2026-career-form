package com.careerform.formanalysis.policy.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.data.mongodb.core.convert.MappingMongoConverter;
import org.springframework.data.mongodb.core.convert.NoOpDbRefResolver;
import org.springframework.data.mongodb.core.mapping.MongoMappingContext;

import com.careerform.formanalysis.policy.infrastructure.mongo.FormAnalysisCompanyDocument;
import com.careerform.formanalysis.policy.infrastructure.mongo.seed.StartupPolicySeedFile;
import com.careerform.formanalysis.policy.infrastructure.config.MongoPolicyMappingConfiguration;
import com.careerform.formanalysis.policy.infrastructure.mongo.FormAnalysisCompanyMongoRepository;
import com.careerform.formanalysis.policy.infrastructure.mongo.FormAnalysisPolicyDocument;
import com.careerform.formanalysis.policy.infrastructure.mongo.FormAnalysisPolicyMongoRepository;
import com.careerform.formanalysis.policy.infrastructure.mongo.seed.LocalCompanyFormPolicySeeder;

class MongoPolicyMappingConfigurationTest {

    @Test
    void preservesDecimalGpaKeysAndBothCompanyPoliciesThroughBsonRoundTrip() {
        var policies = mock(FormAnalysisPolicyMongoRepository.class);
        var captured = ArgumentCaptor.forClass(FormAnalysisPolicyDocument.class);
        new LocalCompanyFormPolicySeeder(mock(FormAnalysisCompanyMongoRepository.class), policies).run(null);
        verify(policies, times(2)).insert(captured.capture());

        try (var context = new AnnotationConfigApplicationContext()) {
            context.register(MongoPolicyMappingConfiguration.class);
            context.registerBean(MappingMongoConverter.class, () ->
                new MappingMongoConverter(NoOpDbRefResolver.INSTANCE, new MongoMappingContext()));
            context.refresh();
            var converter = context.getBean(MappingMongoConverter.class);
            for (var policy : captured.getAllValues()) {
                var bson = new Document();
                converter.write(policy, bson);
                assertThat(converter.read(FormAnalysisPolicyDocument.class, bson)).isEqualTo(policy);
                if (policy.companyKey().equals("hyundai")) {
                    var gpa = bson.getList("fieldRules", Document.class).stream()
                        .filter(rule -> "rcdPerf".equals(rule.getString("structuralName")))
                        .findFirst().orElseThrow().get("valueBinding", Document.class);
                    assertThat(gpa.get("optionMap", Document.class))
                        .containsEntry("4.00", "4.0").containsEntry("4.30", "4.3")
                        .containsEntry("4.50", "4.5").containsEntry("100.00", "100");
                    assertThat(gpa.get("optionCodeMap", Document.class))
                        .containsEntry("4.0", "4").containsEntry("4.3", "4.3");
                }
            }
        }
    }

    @Test
    void readsStoredPoliciesWhoseClassNamesPredateThePackageMove() {
        MappingMongoConverter converter = configuredConverter();
        Document seed = new StartupPolicySeedFile().document();

        for (Document stored : seed.getList("policies", Document.class)) {
            FormAnalysisPolicyDocument policy = converter.read(FormAnalysisPolicyDocument.class, stored);
            assertThat(policy.companyKey()).isEqualTo(stored.getString("companyKey"));
        }
        for (Document stored : seed.getList("companies", Document.class)) {
            assertThat(converter.read(FormAnalysisCompanyDocument.class, stored).companyKey())
                .isEqualTo(stored.getString("companyKey"));
        }
    }

    @Test
    void writesTheSameClassNamesThatAreAlreadyStored() {
        MappingMongoConverter converter = configuredConverter();
        Document stored = new StartupPolicySeedFile().document().getList("policies", Document.class).getFirst();
        FormAnalysisPolicyDocument policy = converter.read(FormAnalysisPolicyDocument.class, stored);

        Document written = new Document();
        converter.write(policy, written);

        assertThat(written.getString("_class")).isEqualTo(stored.getString("_class"));
        assertThat(written.toJson()).doesNotContain("common.domain.binding")
            .contains("com.careerform.formanalysis.application.port.FieldMappingResolver$");
    }

    private static MappingMongoConverter configuredConverter() {
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        context.register(MongoPolicyMappingConfiguration.class);
        context.registerBean(MappingMongoConverter.class, () ->
            new MappingMongoConverter(NoOpDbRefResolver.INSTANCE, new MongoMappingContext()));
        context.refresh();
        return context.getBean(MappingMongoConverter.class);
    }
}
