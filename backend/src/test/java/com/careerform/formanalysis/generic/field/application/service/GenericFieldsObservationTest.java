package com.careerform.formanalysis.generic.field.application.service;

import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.request;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.section;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.text;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.careerform.formanalysis.common.domain.FieldInteractionPolicy;
import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.generic.field.api.dto.response.GenericFieldsResponse;
import com.careerform.formanalysis.generic.field.api.dto.response.GenericFieldsResponse.Status;
import com.careerform.formanalysis.generic.field.application.port.Exchange;
import com.careerform.formanalysis.generic.field.application.port.FieldAnalyzer;
import com.careerform.formanalysis.generic.field.application.port.FieldObservations;
import com.careerform.formanalysis.generic.field.application.port.FieldPolicies;
import com.careerform.formanalysis.generic.field.application.port.PolicyLookup;
import com.careerform.formanalysis.generic.field.domain.FieldMapping;
import com.careerform.formanalysis.generic.field.domain.FieldMappings;
import com.careerform.formanalysis.generic.field.domain.signature.SiteKey;
import com.careerform.formanalysis.generic.field.domain.sitepolicy.SiteDecisions;
import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider.NotRegistered;
import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider.Unavailable;
import com.careerform.formanalysis.policy.application.routing.TestRouters;

@DisplayName("칸 매칭이 끝난 요청을 관측에 넘기기")
class GenericFieldsObservationTest {

    private static final String COMPANY = "careers.career.companyName";
    private static final GenericFieldsRequest REQUEST = request(
        section("career", "경력", "CAREER", text("company", "회사명"), text("role", "직무")));
    private static final FieldMappings ANSWER = new FieldMappings(Map.of(
        "company", new FieldMapping(COMPANY, 0.91, true, null),
        "role", new FieldMapping(null, 0.4, true, null)), 1, Set.of("career"), true);
    private static final FieldPolicies RECORDABLE = request -> PolicyLookup.of(SiteKey.from(request.site()),
        Map.of("company", "signature-company", "role", "signature-role"), SiteDecisions.none());

    private final List<Exchange> handedOff = new ArrayList<>();

    @Test
    @DisplayName("응답을 만든 뒤 요청, 보정 전의 답, 응답에 나간 칸, 완답 섹션, 호출 실패 여부를 넘긴다")
    void handsOffFinishedExchange() {
        GenericFieldsResponse response = service(request -> ANSWER, Optional.of(RECORDABLE), handedOff::add)
            .analyze(REQUEST);

        assertThat(handedOff).singleElement().satisfies(exchange -> {
            assertThat(exchange.request()).isSameAs(REQUEST);
            assertThat(exchange.lookup().signatures()).containsEntry("company", "signature-company");
            assertThat(exchange.aiSlot()).isEqualTo(ANSWER.mappings());
            assertThat(exchange.fields()).isEqualTo(response.fields());
            assertThat(exchange.completeSections()).containsExactly("career");
            assertThat(exchange.callFailed()).isTrue();
        });
    }

    @Test
    @DisplayName("관측을 넘겨도 응답은 넘기지 않을 때와 같다")
    void responseIsUnchangedByObservation() {
        GenericFieldsResponse plain = service(request -> ANSWER, Optional.empty(), null).analyze(REQUEST);
        GenericFieldsResponse observed = service(request -> ANSWER, Optional.of(RECORDABLE), handedOff::add)
            .analyze(REQUEST);

        assertThat(observed.fields()).isEqualTo(plain.fields());
        assertThat(observed.status()).isEqualTo(Status.COMPLETE);
        assertThat(observed.schemaVersion()).isEqualTo(plain.schemaVersion());
    }

    @Test
    @DisplayName("정책을 아직 올리지 못했거나 정책을 쓰지 않는 host의 요청은 넘기지 않는다")
    void doesNotHandOffUnrecordableRequests() {
        FieldPolicies unavailable = request -> PolicyLookup.unavailable(SiteKey.from(request.site()));

        GenericFieldsResponse response = service(request -> ANSWER, Optional.of(unavailable), handedOff::add)
            .analyze(REQUEST);

        assertThat(response.status()).isEqualTo(Status.COMPLETE);
        assertThat(handedOff).isEmpty();
    }

    @Test
    @DisplayName("정책 조회가 실패해도 AI의 답으로 응답하고 넘기지 않는다")
    void answersWhenLookupFails() {
        FieldPolicies broken = request -> {
            throw new IllegalStateException("synthetic lookup failure");
        };

        GenericFieldsResponse response = service(request -> ANSWER, Optional.of(broken), handedOff::add)
            .analyze(REQUEST);

        assertThat(response.fields().getFirst().profileFieldKey()).isEqualTo(COMPANY);
        assertThat(handedOff).isEmpty();
    }

    @Test
    @DisplayName("넘기는 데 실패해도 응답은 그대로 나간다")
    void answersWhenHandOffFails() {
        FieldObservations broken = exchange -> {
            throw new IllegalStateException("synthetic hand-off failure");
        };

        GenericFieldsResponse response = service(request -> ANSWER, Optional.of(RECORDABLE), broken).analyze(REQUEST);

        assertThat(response.status()).isEqualTo(Status.COMPLETE);
        assertThat(response.fields().getFirst().profileFieldKey()).isEqualTo(COMPANY);
    }

    @Test
    @DisplayName("회사 정책이 맡는 요청은 정책을 보지 않고 넘기지도 않는다")
    void staticPolicyRoutesAreNotObserved() {
        List<GenericFieldsRequest> lookedUp = new ArrayList<>();
        FieldPolicies counting = request -> {
            lookedUp.add(request);
            return RECORDABLE.lookUp(request);
        };
        GenericFieldsService service = new GenericFieldsService(Optional.of(request -> ANSWER),
            TestRouters.router((host, path) -> new Unavailable()),
            new FieldInteractionPolicy(), new ProfileFields(), Optional.of(counting), Optional.of(handedOff::add));

        GenericFieldsResponse response = service.analyze(REQUEST);

        assertThat(response.status()).isEqualTo(Status.POLICY_UNAVAILABLE);
        assertThat(lookedUp).isEmpty();
        assertThat(handedOff).isEmpty();
    }

    private static GenericFieldsService service(
        FieldAnalyzer analyzer,
        Optional<FieldPolicies> policies,
        FieldObservations observations
    ) {
        return new GenericFieldsService(Optional.of(analyzer),
            TestRouters.router((host, path) -> new NotRegistered()),
            new FieldInteractionPolicy(), new ProfileFields(), policies, Optional.ofNullable(observations));
    }
}
