package com.careerform.formanalysis.adapter;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.careerform.formanalysis.adapter.field.application.resolver.StoredPolicyFieldMappingResolver;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.FieldRule;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.FieldStructure;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.FieldsFingerprint;
import com.careerform.formanalysis.policy.domain.CompanyFormPolicy.PreparationFingerprint;
import com.careerform.formanalysis.common.domain.binding.DerivedBinding;
import com.careerform.formanalysis.common.domain.binding.DerivedRecipe;
import com.careerform.formanalysis.common.domain.binding.DirectBinding;
import com.careerform.formanalysis.common.domain.match.Match;
import com.careerform.formanalysis.common.domain.match.NoMatch;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.FieldCandidate;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.FormControl;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.FormElement;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.Item;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.Section;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.Site;
import com.careerform.formanalysis.adapter.field.api.dto.request.FieldsAnalysisRequest.Visibility;
import com.careerform.formanalysis.policy.domain.GreetingFormFingerprint;

class GreetingStoredPolicyResolverTest {

    @Test
    void exactNameModeRejectsIdSpoofAndRepeatedItems() {
        CompanyFormPolicy policy = CompanyFormPolicy.create(
            "greeting", 1, PreparationFingerprint.noActions(),
            FieldsFingerprint.anySections(List.of(
                new FieldStructure(GreetingFormFingerprint.NAME,
                    FormElement.INPUT, FormControl.TEXT),
                new FieldStructure(GreetingFormFingerprint.PHONE,
                    FormElement.INPUT, FormControl.TEXT)
            )), List.of(), List.of(
                new FieldRule(GreetingFormFingerprint.NAME,
                    FormElement.INPUT, FormControl.TEXT,
                    new DerivedBinding(DerivedRecipe.KOREAN_FULL_NAME),
                    false, GreetingFormFingerprint.NAME),
                new FieldRule(GreetingFormFingerprint.PHONE,
                    FormElement.INPUT, FormControl.TEXT,
                    new DirectBinding("contact.contact.phoneNumber"),
                    false, GreetingFormFingerprint.PHONE)
            ), ignored -> true
        );
        FieldsAnalysisRequest request = new FieldsAnalysisRequest(
            2, "fields-1", new Site("career.hyundai-autoever.com", "/ko/o/*/apply"),
            List.of(new Section("section-root", null, null, List.of(
                field("name", "random-id", GreetingFormFingerprint.NAME),
                field("phone", "random-id-2", GreetingFormFingerprint.PHONE),
                field("spoof", GreetingFormFingerprint.NAME, "other.name")
            ), List.of(new Item("item-1", List.of(
                field("repeat", "random-id-3", GreetingFormFingerprint.NAME)
            ), "education"))))
        );

        assertThat(new StoredPolicyFieldMappingResolver(policy, true)
            .resolve(request).results()).containsExactly(
                Match.of("name", new DerivedBinding(DerivedRecipe.KOREAN_FULL_NAME)),
                Match.of("phone", new DirectBinding("contact.contact.phoneNumber")),
                new NoMatch("spoof"),
                new NoMatch("repeat")
            );
    }

    private static FieldCandidate field(String id, String domId, String domName) {
        return new FieldCandidate(
            id, FormElement.INPUT, FormControl.TEXT, Visibility.VISIBLE,
            null, domId, domName, null, null, null, null, null
        );
    }
}
