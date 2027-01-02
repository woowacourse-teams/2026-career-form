package com.careerform.formanalysis.generic.field.application.service;

import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.HOST;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.request;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.section;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.select;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.text;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.careerform.formanalysis.common.domain.FieldInteractionPolicy;
import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.common.domain.SectionCategories;
import com.careerform.formanalysis.common.domain.binding.DerivedRecipe;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.FieldCandidate;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.FormControl;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.FormElement;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.InputType;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Section;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.SemanticContext;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Visibility;
import com.careerform.formanalysis.generic.field.api.dto.response.GenericFieldsResponse;
import com.careerform.formanalysis.generic.field.api.dto.response.GenericFieldsResponse.Field;
import com.careerform.formanalysis.generic.field.api.dto.response.GenericFieldsResponse.Status;
import com.careerform.formanalysis.generic.field.application.port.Exchange;
import com.careerform.formanalysis.generic.field.application.port.FieldAnalyzer;
import com.careerform.formanalysis.generic.field.application.port.FieldObservations;
import com.careerform.formanalysis.generic.field.application.port.FieldPolicies;
import com.careerform.formanalysis.generic.field.application.port.PolicyLookup;
import com.careerform.formanalysis.generic.field.application.port.Reasked;
import com.careerform.formanalysis.generic.field.domain.FieldMapping;
import com.careerform.formanalysis.generic.field.domain.FieldMappings;
import com.careerform.formanalysis.generic.field.domain.binding.Binding;
import com.careerform.formanalysis.generic.field.domain.binding.NameBinding;
import com.careerform.formanalysis.generic.field.domain.decision.Inference;
import com.careerform.formanalysis.generic.field.domain.decision.Reason;
import com.careerform.formanalysis.generic.field.domain.signature.FieldSignatures;
import com.careerform.formanalysis.generic.field.domain.signature.SiteKey;
import com.careerform.formanalysis.generic.field.domain.sitepolicy.Decision;
import com.careerform.formanalysis.generic.field.domain.sitepolicy.FieldAnswer;
import com.careerform.formanalysis.generic.field.domain.sitepolicy.FieldDecision;
import com.careerform.formanalysis.generic.field.domain.sitepolicy.SiteDecisions;
import com.careerform.formanalysis.policy.application.port.CompanyFormPolicyProvider.NotRegistered;
import com.careerform.formanalysis.policy.application.routing.TestRouters;

@DisplayName("칸 매칭에 사이트 정책 적용")
class GenericFieldsPolicyTest {

    private static final FieldSignatures SIGNATURES = new FieldSignatures(new SectionCategories(new ProfileFields()));
    private static final String COMPANY = "careers.career.companyName";
    private static final String DEPARTMENT = "careers.career.department";
    private static final String FAMILY_NAME = "personal.personal.koreanFamilyName";
    private static final String VETERAN_NUMBER = "veteran.veteran.veteranNumber";
    private static final String VETERAN_STATUS = "veteran.veteran.veteranStatus";
    private static final String TEST_NAME = "languages.languageTest.testName";
    private static final String TEST_RESULT = "languages.languageTest.grade";
    private static final String SCHOOL_START = "education.university.startDate";
    private static final String SCHOOL_END = "education.university.endDate";
    private static final FieldMapping ABSTAIN = new FieldMapping(null, 0.0, true, null);
    private static final FieldAnswer NO_ANSWER = FieldAnswer.of(null, null, null);
    private static final Binding FULL_NAME = new NameBinding(DerivedRecipe.KOREAN_FULL_NAME);

    private static final GenericFieldsRequest CAREER = request(
        section("career", "경력", "CAREER", text("company", "회사명"), text("role", "직무")));
    private static final Map<String, FieldMapping> CAREER_ANSWERS = Map.of(
        "company", answer(DEPARTMENT, 0.91),
        "role", ABSTAIN);
    private static final GenericFieldsRequest NAME = request(section("personal", "이름", "PERSONAL", text("name", "성명")));
    private static final GenericFieldsRequest STATUS = request(section("status", "보훈", "SENSITIVE",
        select("state", null, "해당", "비해당"), text("number", "등록번호")));

    private final List<Exchange> handedOff = new ArrayList<>();

    @Test
    @DisplayName("정책이 정한 칸은 AI에 묻지 않고 결정이 없는 칸만 묻는다")
    void asksOnlyUndecidedFields() {
        RecordingAnalyzer analyzer = new RecordingAnalyzer(CAREER_ANSWERS);
        FieldPolicies policy = policy(CAREER, Map.of("company", approved(COMPANY, 0.91)));

        GenericFieldsResponse response = service(Optional.of(analyzer), policy).analyze(CAREER);

        assertThat(analyzer.wholeRequests).isZero();
        assertThat(analyzer.skipped).containsExactly(Set.of("company"));
        assertThat(field(response, "company").profileFieldKey()).isEqualTo(COMPANY);
        assertThat(field(response, "role").profileFieldKey()).isNull();
        assertThat(handedOff).singleElement().satisfies(exchange -> {
            assertThat(exchange.lookup().decidedCandidateIds()).containsExactly("company");
            assertThat(exchange.aiSlot().get("company")).isEqualTo(new FieldMapping(COMPANY, 0.91, true, null));
        });
    }

    @Test
    @DisplayName("정책이 없는 사이트는 지금처럼 요청 전체를 묻고 응답도 같다")
    void siteWithoutPolicyAsksWholeRequest() {
        RecordingAnalyzer analyzer = new RecordingAnalyzer(CAREER_ANSWERS);
        GenericFieldsResponse plain = withoutPolicies(new RecordingAnalyzer(CAREER_ANSWERS)).analyze(CAREER);

        GenericFieldsResponse response = service(Optional.of(analyzer), policy(CAREER, Map.of())).analyze(CAREER);

        assertThat(analyzer.wholeRequests).isEqualTo(1);
        assertThat(analyzer.skipped).isEmpty();
        assertThat(response.fields()).isEqualTo(plain.fields());
    }

    @Test
    @DisplayName("통과시킨 칸은 보정이 무엇을 넣든 한 장에 보였던 답과 확신도 1.0으로 나간다")
    void approvedFieldIsFixedToShownAnswer() {
        GenericFieldsResponse corrected = withoutPolicies(new RecordingAnalyzer(Map.of("name", ABSTAIN)))
            .analyze(NAME);
        FieldPolicies policy = policy(NAME, Map.of("name",
            new FieldDecision(Decision.APPROVED, NO_ANSWER, 0.0, FieldAnswer.of(FAMILY_NAME, null, null))));

        GenericFieldsResponse response = service(Optional.of(new RecordingAnalyzer(Map.of())), policy).analyze(NAME);

        // 정책이 없으면 이름 한 칸 규칙이 성명 조합을 넣는 칸이다.
        assertThat(field(corrected, "name").binding()).isEqualTo(FULL_NAME);
        assertThat(field(response, "name")).satisfies(name -> {
            assertThat(name.profileFieldKey()).isEqualTo(FAMILY_NAME);
            assertThat(name.binding()).isNull();
            assertThat(name.inference()).isNull();
            assertThat(name.confidence()).isEqualTo(1.0);
            assertThat(name.reason()).isNull();
        });
    }

    @Test
    @DisplayName("통과시킨 칸의 추론 표시도 한 장에 보였던 대로 나간다")
    void approvedFieldKeepsShownInference() {
        GenericFieldsRequest dates = request(section("education", "학력", "EDUCATION",
            date("start", "pair"), date("end", "pair")));
        Map<String, FieldMapping> answers = Map.of("start", ABSTAIN, "end", answer(SCHOOL_END, 0.95));
        GenericFieldsResponse inferred = withoutPolicies(new RecordingAnalyzer(answers)).analyze(dates);
        FieldPolicies unmarked = policy(dates, Map.of("start", new FieldDecision(Decision.APPROVED, NO_ANSWER,
            0.0, FieldAnswer.of(SCHOOL_START, null, null))));
        FieldPolicies marked = policy(dates, Map.of("start", new FieldDecision(Decision.APPROVED, NO_ANSWER,
            0.0, FieldAnswer.of(SCHOOL_START, null, Inference.PAIRED_DATE))));

        Field withoutMark = field(service(Optional.of(new RecordingAnalyzer(answers)), unmarked).analyze(dates),
            "start");
        Field withMark = field(service(Optional.of(new RecordingAnalyzer(Map.of("end", ABSTAIN))), marked)
            .analyze(dates), "start");

        // 정책이 없으면 쌍 규칙이 시작일에 추론 표시를 붙인다.
        assertThat(field(inferred, "start").inference()).isEqualTo(Inference.PAIRED_DATE);
        assertThat(withoutMark.profileFieldKey()).isEqualTo(SCHOOL_START);
        assertThat(withoutMark.inference()).isNull();
        // 이번 요청에서는 쌍 규칙이 돌지 않았어도 사람이 본 표시가 나간다.
        assertThat(withMark.profileFieldKey()).isEqualTo(SCHOOL_START);
        assertThat(withMark.inference()).isEqualTo(Inference.PAIRED_DATE);
    }

    @ParameterizedTest
    @EnumSource(value = Decision.class, names = {"EXCLUDED", "UNFILLED"})
    @DisplayName("뺀 칸과 채우지 않는 칸은 보정이 무엇을 넣든 AI의 답이 빠진 칸과 같은 형식으로 나간다")
    void excludedAndUnfilledAreFixedToNoAnswer(Decision decision) {
        FieldPolicies named = policy(NAME, Map.of("name",
            new FieldDecision(decision, NO_ANSWER, 0.0, NO_ANSWER)));
        FieldPolicies answered = policy(CAREER, Map.of("role",
            new FieldDecision(decision, FieldAnswer.of(DEPARTMENT, null, null), 0.9, NO_ANSWER)));
        GenericFieldsResponse missing = withoutPolicies(new RecordingAnalyzer(CAREER_ANSWERS)).analyze(CAREER);

        Field name = field(service(Optional.of(new RecordingAnalyzer(Map.of())), named).analyze(NAME), "name");
        Field role = field(service(Optional.of(new RecordingAnalyzer(CAREER_ANSWERS)), answered).analyze(CAREER),
            "role");

        // 이름 한 칸 규칙이 성명 조합을 넣어도 무응답이다.
        assertThat(name.profileFieldKey()).isNull();
        assertThat(name.binding()).isNull();
        assertThat(name.inference()).isNull();
        assertThat(name.confidence()).isZero();
        assertThat(name.reason()).isNull();
        assertThat(role).isEqualTo(field(missing, "role"));
    }

    @Test
    @DisplayName("정책이 정한 칸은 관측 때의 AI 자리의 답과 확신도로 보정에 들어가 다른 칸의 답을 바꾸지 않는다")
    void correctionSeesObservedConfidence() {
        Map<String, FieldMapping> answers = Map.of("state", ABSTAIN, "number", answer(VETERAN_NUMBER, 0.9));
        GenericFieldsResponse observed = withoutPolicies(new RecordingAnalyzer(answers)).analyze(STATUS);
        FieldPolicies policy = policy(STATUS, Map.of("number", approved(VETERAN_NUMBER, 0.9)));

        GenericFieldsResponse response = service(Optional.of(new RecordingAnalyzer(answers)), policy).analyze(STATUS);

        // 확신도 1.0인 상세 칸이 있어야 켜지는 규칙은 관측 때 꺼져 있었다.
        assertThat(field(observed, "state").profileFieldKey()).isNull();
        assertThat(field(response, "number").confidence()).isEqualTo(1.0);
        assertThat(field(response, "state")).isEqualTo(field(observed, "state"));
    }

    @Test
    @DisplayName("관측 때 확신도 1.0으로 켜져 있던 보정 규칙은 정책이 생긴 뒤에도 켜진다")
    void correctionStaysOnWhenObservedSure() {
        Map<String, FieldMapping> answers = Map.of("state", ABSTAIN, "number", answer(VETERAN_NUMBER, 1.0));
        GenericFieldsResponse observed = withoutPolicies(new RecordingAnalyzer(answers)).analyze(STATUS);
        FieldPolicies policy = policy(STATUS, Map.of("number", approved(VETERAN_NUMBER, 1.0)));

        GenericFieldsResponse response = service(Optional.of(new RecordingAnalyzer(answers)), policy).analyze(STATUS);

        assertThat(field(observed, "state").profileFieldKey()).isEqualTo(VETERAN_STATUS);
        assertThat(field(response, "state")).isEqualTo(field(observed, "state"));
    }

    @Test
    @DisplayName("정책이 정한 칸의 응답은 AI가 같은 답을 확신도 1.0으로 냈을 때와 형식이 같다")
    void responseFormatIsUnchanged() {
        Map<String, FieldMapping> sure = Map.of("company", answer(COMPANY, 1.0), "role", answer(DEPARTMENT, 1.0));
        GenericFieldsResponse plain = withoutPolicies(new RecordingAnalyzer(sure)).analyze(CAREER);
        FieldPolicies policy = policy(CAREER, Map.of(
            "company", approved(COMPANY, 0.7),
            "role", approved(DEPARTMENT, 0.7)));

        GenericFieldsResponse response = service(Optional.of(new RecordingAnalyzer(Map.of())), policy).analyze(CAREER);

        assertThat(response.fields()).isEqualTo(plain.fields());
        assertThat(response.schemaVersion()).isEqualTo(3);
        assertThat(response.status()).isEqualTo(Status.COMPLETE);
    }

    @ParameterizedTest
    @ValueSource(strings = {"military.military.exemptionReason", "veteran.veteran.veteranNumber",
        "disability.disability.disabilityType", "health.health.healthDetails"})
    @DisplayName("통과시킨 답이 민감정보 항목이어도 입력 판정은 AI가 같은 답을 냈을 때와 같다")
    void sensitiveAnswerIsAssessedLikeAnAiAnswer(String sensitiveKey) {
        GenericFieldsRequest form = request(section("sensitive", "기타", "SENSITIVE", text("note", "비고")));
        GenericFieldsResponse byModel = withoutPolicies(
            new RecordingAnalyzer(Map.of("note", answer(sensitiveKey, 1.0)))).analyze(form);
        FieldPolicies policy = policy(form, Map.of("note", approved(sensitiveKey, 0.9)));

        Field note = field(service(Optional.of(new RecordingAnalyzer(Map.of())), policy).analyze(form), "note");

        // 개별 확인 여부는 프로필 항목이 정하고 확신도는 보지 않는다.
        assertThat(note.autofillPolicy()).isEqualTo(new ProfileFields().policyOf(sensitiveKey).orElseThrow());
        assertThat(note).isEqualTo(field(byModel, "note"));
    }

    @Test
    @DisplayName("공고 주소가 달라도 칸 서명이 같으면 정책이 답하고, 서명이 달라진 칸과 다른 host의 칸은 AI가 답한다")
    void decisionFollowsHostAndSignature() {
        FieldPolicies policy = policy(CAREER, Map.of("company", approved(COMPANY, 0.91)));
        GenericFieldsRequest otherPosting = request(HOST, "/apply/other-posting",
            section("career", "경력", "CAREER", text("company", "회사명"), text("role", "직무")));
        GenericFieldsRequest changed = request(
            section("career", "경력", "CAREER", text("company", "부서"), text("role", "직무")));
        GenericFieldsRequest otherHost = request("other.example.test", "/apply",
            section("career", "경력", "CAREER", text("company", "회사명"), text("role", "직무")));
        RecordingAnalyzer analyzer = new RecordingAnalyzer(CAREER_ANSWERS);
        GenericFieldsService service = service(Optional.of(analyzer), policy);

        assertThat(field(service.analyze(otherPosting), "company").profileFieldKey()).isEqualTo(COMPANY);
        assertThat(field(service.analyze(changed), "company").profileFieldKey()).isEqualTo(DEPARTMENT);
        assertThat(field(service.analyze(otherHost), "company").profileFieldKey()).isEqualTo(DEPARTMENT);
        assertThat(analyzer.skipped).containsExactly(Set.of("company"));
        assertThat(analyzer.wholeRequests).isEqualTo(2);
    }

    @Test
    @DisplayName("모델이 없거나 섹션 전체가 실패해도 정책이 정한 칸은 채우고 나머지는 지금처럼 분석 실패로 표시한다")
    void decidedFieldsSurviveModelFailure() {
        FieldPolicies policy = policy(CAREER, Map.of("company", approved(COMPANY, 0.91)));
        FieldMapping failed = new FieldMapping(null, 0.0, true, Reason.LLM_UNAVAILABLE);
        FieldAnalyzer failing = new RecordingAnalyzer(Map.of("company", failed, "role", failed)) {
            @Override
            public FieldMappings resolveUndecided(GenericFieldsRequest request, Set<String> decidedCandidateIds) {
                return new FieldMappings(Map.of("company", failed, "role", failed), 1, Set.of(), true);
            }
        };

        GenericFieldsResponse withoutModel = service(Optional.empty(), policy).analyze(CAREER);
        GenericFieldsResponse afterFailure = service(Optional.of(failing), policy).analyze(CAREER);

        for (GenericFieldsResponse response : List.of(withoutModel, afterFailure)) {
            assertThat(field(response, "company").profileFieldKey()).isEqualTo(COMPANY);
            assertThat(field(response, "company").reason()).isNull();
            assertThat(field(response, "role").profileFieldKey()).isNull();
            assertThat(field(response, "role").reason()).isEqualTo(Reason.LLM_UNAVAILABLE);
        }
    }

    @Test
    @DisplayName("감시가 쓰는 다시 묻기는 정책을 보지 않고 요청 전체를 물어 AI 자리의 답을 만든다")
    void reaskAsksTheWholeRequestWithoutPolicy() {
        RecordingAnalyzer analyzer = new RecordingAnalyzer(CAREER_ANSWERS);
        FieldPolicies policy = policy(CAREER, Map.of("company", approved(COMPANY, 0.91)));
        service(Optional.of(analyzer), policy).analyze(CAREER);
        int askedWholeBefore = analyzer.wholeRequests;

        Reasked reasked = handedOff.getLast().reask().get();

        // 응답을 만들 때는 다시 묻지 않는다. 감시가 부를 때만 묻는다.
        assertThat(askedWholeBefore).isZero();
        assertThat(analyzer.wholeRequests).isEqualTo(1);
        assertThat(reasked.aiSlot()).isEqualTo(CAREER_ANSWERS);
        assertThat(reasked.completeSections()).containsExactly("career");
        assertThat(reasked.modelCalls()).isEqualTo(1);
    }

    @Test
    @DisplayName("다시 물은 답에도 구조로 정해지는 칸에는 구조 규칙의 답이 먼저 들어간다")
    void reaskPutsStructuralAnswersFirst() {
        FieldCandidate acquired = new FieldCandidate("acquired", FormElement.INPUT, FormControl.TEXT,
            Visibility.VISIBLE, "취득일", null, null, null, null, null, null, null,
            new SemanticContext(null, InputType.DATE, null, null, null, null, null, null), null);
        GenericFieldsRequest form = request(section("certificate", "자격증", "CERTIFICATE", acquired,
            text("name", "자격증명")));
        RecordingAnalyzer analyzer = new RecordingAnalyzer(Map.of("acquired", answer(COMPANY, 0.9)));
        FieldPolicies policy = policy(form, Map.of("name", approved("certifications.certificate.name", 0.9)));
        service(Optional.of(analyzer), policy).analyze(form);

        Reasked reasked = handedOff.getLast().reask().get();

        assertThat(reasked.aiSlot().get("acquired"))
            .isEqualTo(new FieldMapping("certifications.certificate.acquisitionDate", 1.0, true, null));
    }

    @Test
    @DisplayName("관측한 답으로 만든 정책은 어느 칸을 정하든 결정이 없는 칸의 답을 관측 때와 같게 둔다")
    void undecidedAnswersMatchObservedRun() {
        GenericFieldsRequest form = request(
            section("personal", "이름", "PERSONAL", text("name", "성명"), text("birth", "생년월일")),
            section("education", "학력", "EDUCATION", date("start", "pair"), date("end", "pair")),
            section("language", "어학", "LANGUAGE", text("test", "시험"), select("grade", "등급", "A", "B"),
                text("score", "점수")),
            section("status", "보훈", "SENSITIVE", select("state", null, "해당", "비해당"), text("number", "등록번호")));
        Map<String, FieldMapping> answers = Map.of(
            "name", answer("personal.personal.koreanGivenName", 0.5),
            "birth", answer("personal.personal.birthDate", 0.95),
            "start", ABSTAIN,
            "end", answer(SCHOOL_END, 0.95),
            "test", answer(TEST_NAME, 0.95),
            "grade", ABSTAIN,
            "score", ABSTAIN,
            "state", ABSTAIN,
            "number", answer(VETERAN_NUMBER, 0.9));
        GenericFieldsResponse observed = service(Optional.of(new RecordingAnalyzer(answers)), policy(form, Map.of()))
            .analyze(form);
        Exchange observation = handedOff.getLast();
        List<String> candidateIds = form.fieldCandidateIdsInTraversalOrder();

        // 확신도를 보는 규칙, 쌍으로 추론한 날짜, 어학 점수와 등급이 모두 돌아야 뜻이 있는 견줌이다.
        assertThat(field(observed, "name").binding()).isEqualTo(FULL_NAME);
        assertThat(field(observed, "start").inference()).isEqualTo(Inference.PAIRED_DATE);
        assertThat(field(observed, "score").inference()).isEqualTo(Inference.LANGUAGE_SCORE);
        assertThat(field(observed, "grade").profileFieldKey()).isEqualTo(TEST_RESULT);
        for (String alone : candidateIds) {
            assertSameAsObserved(form, answers, observed, decisionsFrom(observation, observed, Set.of(alone)));
            Set<String> others = new HashSet<>(candidateIds);
            others.remove(alone);
            assertSameAsObserved(form, answers, observed, decisionsFrom(observation, observed, others));
        }
    }

    /** 정한 칸은 사람이 본 답과 확신도 1.0으로, 나머지 칸은 관측 때와 똑같이 나가야 한다. */
    private void assertSameAsObserved(
        GenericFieldsRequest form,
        Map<String, FieldMapping> answers,
        GenericFieldsResponse observed,
        Map<String, FieldDecision> decisions
    ) {
        GenericFieldsResponse response = service(Optional.of(new RecordingAnalyzer(answers)), policy(form, decisions))
            .analyze(form);

        for (Field expected : observed.fields()) {
            Field actual = field(response, expected.candidateId());
            if (!decisions.containsKey(expected.candidateId())) {
                assertThat(actual).as("결정이 없는 칸 %s, 정한 칸 %s", expected.candidateId(), decisions.keySet())
                    .isEqualTo(expected);
                continue;
            }
            assertThat(actual.profileFieldKey()).isEqualTo(expected.profileFieldKey());
            assertThat(actual.binding()).isEqualTo(expected.binding());
            assertThat(actual.inference()).isEqualTo(expected.inference());
            assertThat(actual.autofillPolicy()).isEqualTo(expected.autofillPolicy());
        }
    }

    /** 검토에서 확인했을 때처럼, 관측한 AI 자리의 답과 응답에 나간 답으로 결정을 만든다. */
    private static Map<String, FieldDecision> decisionsFrom(
        Exchange observation,
        GenericFieldsResponse observed,
        Set<String> candidateIds
    ) {
        Map<String, FieldDecision> decisions = new LinkedHashMap<>();
        for (String candidateId : candidateIds) {
            FieldMapping ai = observation.aiSlot().get(candidateId);
            Field shown = field(observed, candidateId);
            FieldAnswer shownAnswer = FieldAnswer.of(shown.profileFieldKey(), shown.binding(), shown.inference());
            decisions.put(candidateId, new FieldDecision(
                shownAnswer.answered() ? Decision.APPROVED : Decision.UNFILLED,
                FieldAnswer.of(ai.profileFieldKey(), ai.binding(), null), ai.confidence(), shownAnswer));
        }
        return decisions;
    }

    /** 요청의 칸 식별자로 그 host의 결정을 만든다. 칸 서명은 실제 계산을 쓴다. */
    private static FieldPolicies policy(GenericFieldsRequest decidedOn, Map<String, FieldDecision> byCandidateId) {
        Map<String, String> signatures = SIGNATURES.of(decidedOn);
        Map<String, FieldDecision> bySignature = new HashMap<>();
        byCandidateId.forEach((candidateId, decision) -> bySignature.put(signatures.get(candidateId), decision));
        SiteKey decidedSite = SiteKey.from(decidedOn.site());
        return request -> {
            SiteKey site = SiteKey.from(request.site());
            SiteDecisions decisions = site.equals(decidedSite) ? SiteDecisions.of(1, 1, bySignature)
                : SiteDecisions.none();
            return PolicyLookup.of(site, SIGNATURES.of(request), decisions);
        };
    }

    /** AI 자리의 답과 사람이 본 답이 같은 통과 결정. */
    private static FieldDecision approved(String profileFieldKey, double observedConfidence) {
        FieldAnswer answer = FieldAnswer.of(profileFieldKey, null, null);
        return new FieldDecision(Decision.APPROVED, answer, observedConfidence, answer);
    }

    private static FieldMapping answer(String profileFieldKey, double confidence) {
        return new FieldMapping(profileFieldKey, confidence, true, null);
    }

    /** 같은 묶음에 놓인 날짜 입력 칸. 쌍 규칙이 보는 모양이다. */
    private static FieldCandidate date(String candidateId, String containerId) {
        return new FieldCandidate(candidateId, FormElement.INPUT, FormControl.TEXT, Visibility.VISIBLE, candidateId,
            null, null, "YYYY-MM", null, true, null, null,
            new SemanticContext(null, InputType.TEXT, null, null, null, null, null, null), containerId);
    }

    private static Field field(GenericFieldsResponse response, String candidateId) {
        return response.fields().stream()
            .filter(field -> field.candidateId().equals(candidateId))
            .findFirst()
            .orElseThrow();
    }

    private GenericFieldsService service(Optional<FieldAnalyzer> analyzer, FieldPolicies policies) {
        FieldObservations observations = handedOff::add;
        return new GenericFieldsService(analyzer,
            TestRouters.router((host, path) -> new NotRegistered()),
            new FieldInteractionPolicy(), new ProfileFields(), Optional.of(policies), Optional.of(observations));
    }

    private static GenericFieldsService withoutPolicies(FieldAnalyzer analyzer) {
        return GenericFieldsService.withoutPolicies(Optional.of(analyzer),
            TestRouters.router((host, path) -> new NotRegistered()),
            new FieldInteractionPolicy(), new ProfileFields());
    }

    /** 정해 둔 답을 돌려주고 어떻게 물었는지 적는 분석기. 실제 분석기처럼 묻지 않은 칸은 답이 빠진 칸으로 돌려준다. */
    private static class RecordingAnalyzer implements FieldAnalyzer {

        private final Map<String, FieldMapping> answers;
        private final List<Set<String>> skipped = new ArrayList<>();
        private int wholeRequests;

        RecordingAnalyzer(Map<String, FieldMapping> answers) {
            this.answers = answers;
        }

        @Override
        public FieldMappings resolve(GenericFieldsRequest request) {
            wholeRequests++;
            return answered(request, Set.of());
        }

        @Override
        public FieldMappings resolveUndecided(GenericFieldsRequest request, Set<String> decidedCandidateIds) {
            skipped.add(Set.copyOf(decidedCandidateIds));
            return answered(request, decidedCandidateIds);
        }

        private FieldMappings answered(GenericFieldsRequest request, Set<String> decidedCandidateIds) {
            Map<String, FieldMapping> mappings = new HashMap<>();
            for (String candidateId : request.fieldCandidateIdsInTraversalOrder()) {
                mappings.put(candidateId, decidedCandidateIds.contains(candidateId)
                    ? ABSTAIN
                    : answers.getOrDefault(candidateId, ABSTAIN));
            }
            Set<String> sections = new HashSet<>();
            request.sections().stream().map(Section::sectionId).forEach(sections::add);
            return new FieldMappings(mappings, 1, sections, false);
        }
    }
}
