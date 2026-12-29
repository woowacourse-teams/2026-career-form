package com.careerform.formanalysis.adapter.preparation.application.resolver;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import com.careerform.formanalysis.adapter.preparation.application.resolver.StoredPolicyPreparationResolver;
import com.careerform.formanalysis.adapter.preparation.application.resolver.PreparationResolver;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.ActionKind;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.ActionRule;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.ActionStructure;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.FieldRule;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.FieldStructure;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.FieldsFingerprint;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.PreparationFingerprint;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest.ActionCandidate;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest.FormControl;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest.FormElement;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest.Section;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest.Site;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest.Visibility;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicyFixture;

import tools.jackson.databind.ObjectMapper;

@DisplayName("저장된 회사 정책 Action Resolver")
class StoredPolicyPreparationResolverTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    @DisplayName("저장된 실제 폼 add rule을 요청 후보 순서대로 반환한다")
    void resolvesStoredRulesInCandidateOrder() throws Exception {
        PreparationAnalysisRequest request = objectMapper.readValue(
            fixture("sk-preparation-current-v2.json"),
            PreparationAnalysisRequest.class
        );

        PreparationResolver.Resolution resolution = new StoredPolicyPreparationResolver(
            CompanyFormPolicyFixture.sk()
        ).resolve(request);

        assertThat(resolution).isEqualTo(new PreparationResolver.Resolution(
            2,
            "sk-current-preparation-redacted",
            List.of(
                new PreparationResolver.SelectOptionAction(
                    "action-select-military-status",
                    "military.military.militaryStatus",
                    null,
                    "section-1",
                    null
                ),
                new PreparationResolver.AddAction("action-add-university"),
                new PreparationResolver.AddAction("action-add-career"),
                new PreparationResolver.AddAction("action-add-certificate"),
                new PreparationResolver.AddAction("action-add-language-test")
            )
        ));
    }

    @Test
    @DisplayName("알려진 rule도 실행 불가능하거나 구조 이름이 없으면 NO_ACTION이다")
    void closesIneligibleAndUnnamedCandidates() {
        PreparationAnalysisRequest request = new PreparationAnalysisRequest(
            2,
            "stored-policy-ineligible-actions",
            new Site("www.skcareers.com", "/Application/Index/{postingId}"),
            List.of(new Section(
                "section-profile",
                null,
                null,
                List.of(
                    action(
                        "action-hidden",
                        "btnAddCert",
                        Visibility.HIDDEN,
                        null
                    ),
                    action(
                        "action-disabled",
                        "btnAddCareer",
                        Visibility.VISIBLE,
                        true
                    ),
                    action(
                        "action-unnamed",
                        null,
                        Visibility.VISIBLE,
                        null
                    )
                ),
                null
            ))
        );

        PreparationResolver.Resolution resolution = new StoredPolicyPreparationResolver(
            CompanyFormPolicyFixture.sk()
        ).resolve(request);

        assertThat(resolution.results()).containsExactly(
            new PreparationResolver.NoAction("action-hidden"),
            new PreparationResolver.NoAction("action-disabled"),
            new PreparationResolver.NoAction("action-unnamed")
        );
    }

    @Test
    @DisplayName("현대 주소 검색은 정책의 가상 ID와 실제 DOM name이 모두 맞을 때만 허용한다")
    void resolvesHyundaiAddressSearchWithExactPolicyIdentity() {
        PreparationAnalysisRequest request = new PreparationAnalysisRequest(
            2,
            "hyundai-address-actions",
            new Site("talent.hyundai.com", "/apply/applyWrite.hc"),
            List.of(new Section(
                "section-root", null, null,
                List.of(
                    new ActionCandidate(
                        "address-exact",
                        FormElement.INPUT,
                        FormControl.BUTTON,
                        Visibility.VISIBLE,
                        "우편번호",
                        "hyundai:search:address",
                        "postCd",
                        null,
                        null,
                        null
                    ),
                    new ActionCandidate(
                        "address-wrong-name",
                        FormElement.INPUT,
                        FormControl.BUTTON,
                        Visibility.VISIBLE,
                        "우편번호",
                        "hyundai:search:address",
                        "addr",
                        null,
                        null,
                        null
                    )
                ),
                null
            ))
        );

        assertThat(new StoredPolicyPreparationResolver(hyundaiAddressPolicy())
            .resolve(request).results())
            .containsExactly(
                new PreparationResolver.SearchAddressAction("address-exact"),
                new PreparationResolver.NoAction("address-wrong-name")
            );
    }

    private static ActionCandidate action(
        String candidateId,
        String domName,
        Visibility visibility,
        Boolean disabled
    ) {
        return new ActionCandidate(
            candidateId,
            FormElement.BUTTON,
            FormControl.BUTTON,
            visibility,
            null,
            null,
            domName,
            disabled,
            null,
            null
        );
    }

    private static CompanyFormPolicy hyundaiAddressPolicy() {
        ActionStructure address = new ActionStructure(
            List.of("hyundai:search:address"),
            FormElement.INPUT,
            FormControl.BUTTON,
            "postCd"
        );
        return CompanyFormPolicy.create(
            "hyundai",
            4,
            new PreparationFingerprint(
                java.util.Set.of("section-root"),
                List.of(address)
            ),
            new FieldsFingerprint(
                java.util.Set.of("section-root"),
                List.of(new FieldStructure(
                    "synthetic-field",
                    FieldsAnalysisRequest.FormElement.INPUT,
                    FieldsAnalysisRequest.FormControl.TEXT
                ))
            ),
            List.of(new ActionRule(
                "hyundai:search:address",
                ActionKind.SEARCH_ADDRESS,
                null
            )),
            List.of(new FieldRule(
                "synthetic-field",
                FieldsAnalysisRequest.FormElement.INPUT,
                FieldsAnalysisRequest.FormControl.TEXT,
                "contact.contact.email"
            )),
            ignored -> true
        );
    }

    private static String fixture(String name) throws Exception {
        return new ClassPathResource("formanalysis/" + name)
            .getContentAsString(StandardCharsets.UTF_8);
    }
}
