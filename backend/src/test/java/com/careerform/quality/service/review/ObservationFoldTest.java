package com.careerform.quality.service.review;

import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.request;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.rowText;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.section;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.text;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.FieldCandidate;
import com.careerform.formanalysis.generic.field.application.port.Exchange;
import com.careerform.formanalysis.generic.field.domain.binding.DatePart;
import com.careerform.formanalysis.generic.field.domain.binding.DatePartBinding;
import com.careerform.formanalysis.generic.field.domain.decision.Inference;
import com.careerform.formanalysis.generic.field.domain.sitepolicy.Decision;
import com.careerform.formanalysis.generic.field.domain.sitepolicy.FieldAnswer;
import com.careerform.formanalysis.generic.field.domain.sitepolicy.FieldDecision;
import com.careerform.formanalysis.generic.field.domain.sitepolicy.SiteDecisions;
import com.careerform.quality.domain.review.AnswerCount;
import com.careerform.quality.domain.review.ObservedField;
import com.careerform.quality.domain.review.ReviewAnswer;
import com.careerform.quality.domain.review.SiteObservation;

@DisplayName("요청 하나를 사이트 관측에 합치기")
class ObservationFoldTest {

    private static final String SITE = "0123456789abcdef0123456789abcdef";
    private static final String HOST = "careers.example.test";
    private static final String COMPANY = "careers.career.companyName";
    private static final String START = "careers.career.startDate";
    private static final GenericFieldsRequest REQUEST = request(
        section("career", "경력", "CAREER", text("company", "회사명"), text("start", "입사일")),
        section("project", "프로젝트", "PROJECT", text("project", "프로젝트명")));
    private static final Map<String, String> SIGNATURE = Exchanges.SIGNATURES.of(REQUEST);

    private final SiteObservation empty = SiteObservation.start(SITE, HOST, 1);

    @Test
    @DisplayName("요청 수와 요청이 온 서로 다른 날짜 수, 마지막 요청 날짜를 센다")
    void countsRequestsAndDistinctDays() {
        Exchange exchange = Exchanges.of(REQUEST).build();

        SiteObservation sameDay = fold(fold(empty, exchange, "2030-01-03"), exchange, "2030-01-03");
        SiteObservation nextDay = fold(sameDay, exchange, "2030-01-04");

        assertThat(sameDay.requests()).isEqualTo(2);
        assertThat(sameDay.days()).isEqualTo(1);
        assertThat(nextDay.requests()).isEqualTo(3);
        assertThat(nextDay.days()).isEqualTo(2);
        assertThat(nextDay.lastRequestedOn()).isEqualTo("2030-01-04");
        assertThat(nextDay.docVersion()).isEqualTo(3);
    }

    @Test
    @DisplayName("완답 섹션의 칸마다 서명, 이름, 섹션, 종류, 두 답과 확신도를 적는다")
    void recordsFieldsOfCompleteSections() {
        Exchange exchange = Exchanges.of(REQUEST)
            .answered("company", COMPANY, 0.91)
            .ai("start", START, null, 0.72)
            .shown("start", START, new DatePartBinding(DatePart.YEAR), Inference.PAIRED_DATE)
            .complete("career")
            .build();

        SiteObservation folded = fold(empty, exchange, "2030-01-03");

        assertThat(folded.fields()).containsExactly(
            new ObservedField(SIGNATURE.get("company"), "회사명", "경력", "CAREER", "TEXT", 1, 0.91,
                List.of(AnswerCount.of(ReviewAnswer.of(COMPANY, null, null), 1)),
                List.of(AnswerCount.of(ReviewAnswer.of(COMPANY, null, null), 1))),
            new ObservedField(SIGNATURE.get("start"), "employment start date", "경력", "CAREER", "TEXT", 1, 0.72,
                List.of(AnswerCount.of(ReviewAnswer.of(START, null, null), 1)),
                List.of(AnswerCount.of(ReviewAnswer.of(START, "DATE_PART:YEAR", "PAIRED_DATE"), 1))));
    }

    @Test
    @DisplayName("주 공급자가 다 답하지 못한 섹션의 칸은 적지 않고 요청 수만 센다")
    void skipsFieldsOfIncompleteSections() {
        Exchange exchange = Exchanges.of(REQUEST)
            .answered("company", COMPANY, 0.9).answered("project", "projects.project.projectName", 0.9)
            .complete("project")
            .build();

        SiteObservation folded = fold(empty, exchange, "2030-01-03");

        assertThat(folded.requests()).isEqualTo(1);
        assertThat(folded.fields()).extracting(ObservedField::signature).containsExactly(SIGNATURE.get("project"));
    }

    @Test
    @DisplayName("볼 칸이 있는데 주 공급자가 다 답하지 못한 섹션을 넘긴 섹션으로 센다")
    void countsIncompleteSectionsWithSomethingToObserve() {
        Exchange exchange = Exchanges.of(REQUEST)
            .answered("company", COMPANY, 0.9).answered("project", "projects.project.projectName", 0.9)
            .complete("project")
            .build();

        assertThat(ObservationFold.skippedSections(exchange)).isEqualTo(1);
    }

    @Test
    @DisplayName("모든 섹션을 다 답했으면 넘긴 섹션은 없다")
    void countsNoSkippedSectionWhenAllAreComplete() {
        Exchange exchange = Exchanges.of(REQUEST)
            .answered("company", COMPANY, 0.9).answered("project", "projects.project.projectName", 0.9)
            .complete("career", "project")
            .build();

        assertThat(ObservationFold.skippedSections(exchange)).isZero();
    }

    @Test
    @DisplayName("AI에 묻지 않아 답이 없는 섹션은 넘긴 섹션으로 세지 않는다")
    void doesNotCountSectionsThatWereNotAsked() {
        Exchange exchange = Exchanges.of(REQUEST)
            .answered("company", COMPANY, 0.9)
            .complete("career")
            .build();

        assertThat(ObservationFold.skippedSections(exchange)).isZero();
    }

    @Test
    @DisplayName("정책이 모든 칸을 정해 AI에 묻지 않은 섹션은 넘긴 섹션으로 세지 않는다")
    void doesNotCountSectionsFullyDecidedByPolicy() {
        FieldAnswer company = FieldAnswer.of(COMPANY, null, null);
        FieldAnswer start = FieldAnswer.of(START, null, null);
        SiteDecisions decisions = SiteDecisions.of(1, 1, Map.of(
            SIGNATURE.get("company"), new FieldDecision(Decision.APPROVED, company, 0.91, company),
            SIGNATURE.get("start"), new FieldDecision(Decision.APPROVED, start, 0.9, start)));
        Exchange exchange = Exchanges.of(REQUEST)
            .answered("company", COMPANY, 1.0).answered("start", START, 1.0)
            .answered("project", "projects.project.projectName", 0.9)
            .complete("project")
            .decisions(decisions)
            .build();

        assertThat(ObservationFold.skippedSections(exchange)).isZero();
    }

    @Test
    @DisplayName("AI가 답하지 않은 칸도 무응답이라는 답으로 센다")
    void countsNoAnswerAsAnAnswer() {
        Exchange exchange = Exchanges.of(REQUEST).answered("company", null, 0.4).complete("career").build();

        ObservedField field = fold(empty, exchange, "2030-01-03").fields().getFirst();

        assertThat(field.aiAnswers()).containsExactly(AnswerCount.of(ReviewAnswer.NONE, 1));
        assertThat(field.shownAnswers()).containsExactly(AnswerCount.of(ReviewAnswer.NONE, 1));
    }

    @Test
    @DisplayName("한 요청에 서명이 같은 칸이 여럿이어도 한 번만 센다")
    void countsEachSignatureOncePerRequest() {
        GenericFieldsRequest rows = request(section("career", "경력", "CAREER",
            rowText("company-1", "회사명", "career-rows", 0, 2), rowText("company-2", "회사명", "career-rows", 1, 2)));
        Exchange exchange = Exchanges.of(rows)
            .answered("company-1", COMPANY, 0.9).answered("company-2", COMPANY, 0.8).complete("career").build();

        SiteObservation folded = fold(empty, exchange, "2030-01-03");

        assertThat(folded.fields()).singleElement().satisfies(field -> {
            assertThat(field.seen()).isEqualTo(1);
            assertThat(field.minConfidence()).isEqualTo(0.8);
            assertThat(field.aiAnswers()).containsExactly(AnswerCount.of(ReviewAnswer.of(COMPANY, null, null), 1));
        });
    }

    @Test
    @DisplayName("한 요청에서 서명이 같은 칸들의 답이 서로 다르면 답이 갈린 칸으로 적는다")
    void recordsDisagreementWithinOneRequest() {
        GenericFieldsRequest rows = request(section("career", "경력", "CAREER",
            rowText("company-1", "회사명", "career-rows", 0, 2), rowText("company-2", "회사명", "career-rows", 1, 2)));
        Exchange exchange = Exchanges.of(rows)
            .answered("company-1", COMPANY, 0.9).answered("company-2", "careers.career.department", 0.9)
            .complete("career").build();

        SiteObservation twice = fold(fold(empty, exchange, "2030-01-03"), exchange, "2030-01-04");

        ObservedField field = twice.fields().getFirst();
        assertThat(field.seen()).isEqualTo(2);
        assertThat(field.aiAnswers()).hasSize(2);
        assertThat(field.candidate()).isFalse();
        assertThat(twice.candidates()).isEmpty();
    }

    @Test
    @DisplayName("두 번 이상 보였고 두 답이 늘 같았고 이름이 있는 칸만 후보 칸이다")
    void listsCandidateSignatures() {
        GenericFieldsRequest withUnnamed = request(
            section("career", "경력", "CAREER", text("company", "회사명"), text("unnamed", "직무")));
        Exchange exchange = Exchanges.of(withUnnamed)
            .answered("company", COMPANY, 0.9).answered("unnamed", "careers.career.position", 0.9)
            .complete("career").build();

        SiteObservation once = fold(empty, exchange, "2030-01-03");
        SiteObservation twice = fold(once, exchange, "2030-01-04");

        assertThat(once.candidates()).isEmpty();
        assertThat(twice.fields()).extracting(ObservedField::name).containsExactly("회사명", "");
        assertThat(twice.candidates()).containsExactly(Exchanges.SIGNATURES.of(withUnnamed).get("company"));
    }

    @Test
    @DisplayName("요청마다 답이 달랐던 칸은 후보에서 빠지고 답별 횟수와 확신도 최솟값이 남는다")
    void answersChangingAcrossRequestsAreNotCandidates() {
        Exchange first = Exchanges.of(REQUEST).answered("company", COMPANY, 0.9).complete("career").build();
        Exchange second = Exchanges.of(REQUEST).answered("company", null, 0.3).complete("career").build();

        SiteObservation folded = fold(fold(fold(empty, first, "2030-01-03"), second, "2030-01-03"), first,
            "2030-01-04");

        ObservedField field = folded.fields().getFirst();
        assertThat(field.seen()).isEqualTo(3);
        assertThat(field.minConfidence()).isEqualTo(0.3);
        assertThat(field.aiAnswers()).containsExactly(
            AnswerCount.of(ReviewAnswer.of(COMPANY, null, null), 2), AnswerCount.of(ReviewAnswer.NONE, 1));
        assertThat(folded.candidates()).isEmpty();
    }

    @Test
    @DisplayName("칸이 1,000개가 되면 새 서명은 더하지 않고 있던 칸은 계속 센다")
    void capsFieldsAtOneThousand() {
        List<FieldCandidate> many = new ArrayList<>();
        for (int index = 0; index < 1_000; index++) {
            many.add(text("c" + index, "회사명 " + index));
        }
        GenericFieldsRequest wide = request(section("career", "경력", "CAREER", many.toArray(FieldCandidate[]::new)));
        Exchanges answers = Exchanges.of(wide).complete("career");
        many.forEach(candidate -> answers.answered(candidate.candidateId(), COMPANY, 0.9));
        SiteObservation full = fold(empty, answers.build(), "2030-01-03");
        assertThat(full.fields()).hasSize(1_000);

        SiteObservation folded = fold(fold(full, Exchanges.of(REQUEST)
            .answered("project", "projects.project.projectName", 0.9).complete("project").build(), "2030-01-04"),
            answers.build(), "2030-01-04");

        assertThat(folded.fields()).hasSize(1_000);
        assertThat(folded.fields()).allSatisfy(field -> assertThat(field.seen()).isEqualTo(2));
        assertThat(folded.requests()).isEqualTo(3);
    }

    @Test
    @DisplayName("정책이 정한 칸은 AI에 묻지 않았으므로 적지 않고 요청 수만 센다")
    void skipsFieldsDecidedByPolicy() {
        FieldAnswer company = FieldAnswer.of(COMPANY, null, null);
        SiteDecisions decisions = SiteDecisions.of(1, 1, Map.of(SIGNATURE.get("company"),
            new FieldDecision(Decision.APPROVED, company, 0.91, company)));
        Exchange exchange = Exchanges.of(REQUEST)
            .answered("company", COMPANY, 1.0)
            .answered("start", START, 0.72)
            .complete("career")
            .decisions(decisions)
            .build();

        SiteObservation folded = fold(empty, exchange, "2030-01-03");

        assertThat(folded.requests()).isEqualTo(1);
        assertThat(folded.fields()).extracting(ObservedField::signature).containsExactly(SIGNATURE.get("start"));
    }

    private static SiteObservation fold(SiteObservation observation, Exchange exchange, String today) {
        return observation.observed(today, ObservationFold.sightings(exchange, Exchanges.CATEGORIES));
    }
}
