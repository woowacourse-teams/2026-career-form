package com.careerform.formanalysis.policy.infrastructure.mongo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataAccessResourceFailureException;

import com.careerform.formanalysis.policy.infrastructure.mongo.FormAnalysisPolicyMongoRepository;
import com.careerform.formanalysis.policy.infrastructure.mongo.MongoGreetingPolicyProvider;
import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider.Available;
import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider.Unavailable;
import com.careerform.formanalysis.policy.infrastructure.mongo.factory.GreetingCompanyFormPolicyFactory;

@DisplayName("Greeting 공통 정책 조회")
@ExtendWith(OutputCaptureExtension.class)
class MongoGreetingPolicyProviderTest {

    private final FormAnalysisPolicyMongoRepository policies =
        mock(FormAnalysisPolicyMongoRepository.class);
    private final ProfileFields profileFields = new ProfileFields();

    @Test
    @DisplayName("두 도메인이 공유할 Greeting 버전 9 정책을 읽는다")
    void loadsTheSharedPolicy() {
        when(policies.findByCompanyKeyAndVersion("greeting", 9))
            .thenReturn(Optional.of(GreetingCompanyFormPolicyFactory.create()));

        Object result = new MongoGreetingPolicyProvider(null, policies, profileFields, 9).find();

        assertThat(result).isInstanceOfSatisfying(Available.class, available -> {
            assertThat(available.policy().companyKey()).isEqualTo("greeting");
            assertThat(available.policy().version()).isEqualTo(9);
            assertThat(available.policy().fieldRules()).extracting(rule -> rule.structuralName())
                .contains("basicInformation.name", "basicInformation.phoneNumber.nationalNumber",
                    "educationalBackground.universities.*.schoolName");
        });
    }

    @Test
    @DisplayName("정책이 없거나 조회에 실패하면 범용으로 넘기지 않는다")
    void reportsUnavailableForMissingOrFailedPolicy() {
        when(policies.findByCompanyKeyAndVersion("greeting", 9))
            .thenReturn(Optional.empty())
            .thenThrow(new DataAccessResourceFailureException("synthetic-db-failure"));
        MongoGreetingPolicyProvider provider =
            new MongoGreetingPolicyProvider(null, policies, profileFields, 9);

        assertThat(provider.find()).isInstanceOf(Unavailable.class);
        assertThat(provider.find()).isInstanceOf(Unavailable.class);
    }

    @Test
    @DisplayName("유효하지 않은 활성 버전은 정책 조회 없이 차단한다")
    void rejectsInvalidActiveVersion() {
        assertThat(new MongoGreetingPolicyProvider(null, policies, profileFields, 0).find())
            .isInstanceOf(Unavailable.class);
    }

    @Test
    void recordsLookupDurationAndFailureTypeWithoutExceptionDetails(CapturedOutput output) {
        when(policies.findByCompanyKeyAndVersion("greeting", 9))
            .thenThrow(new DataAccessResourceFailureException("synthetic-private-db-query"));

        assertThat(new MongoGreetingPolicyProvider(null, policies, profileFields, 9).find())
            .isInstanceOf(Unavailable.class);
        assertThat(output.getAll()).contains("failure=DataAccessResourceFailureException", "durationMs=")
            .doesNotContain("synthetic-private-db-query");
    }
}
