package com.careerform.quality.service.review;

import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.request;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.section;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.text;
import static com.careerform.quality.service.review.ReviewScenario.COMPANY;
import static com.careerform.quality.service.review.ReviewScenario.FORM;
import static com.careerform.quality.service.review.ReviewScenario.HOST;
import static com.careerform.quality.service.review.ReviewScenario.SIGNATURE;
import static com.careerform.quality.service.review.ReviewScenario.SITE;
import static com.careerform.quality.service.review.ReviewScenario.answers;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.generic.field.domain.binding.DatePart;
import com.careerform.formanalysis.generic.field.domain.binding.DatePartBinding;
import com.careerform.formanalysis.generic.field.domain.decision.Inference;
import com.careerform.formanalysis.generic.field.domain.signature.FieldName;
import com.careerform.formanalysis.generic.field.domain.signature.SiteKey;
import com.careerform.quality.domain.review.ReviewCause;
import com.careerform.quality.dto.response.ReviewSheetResponse;
import com.careerform.quality.dto.response.ReviewSheetResponse.Row;
import com.careerform.quality.dto.response.ReviewSheetResponse.Section;
import com.careerform.quality.dto.response.ReviewSheetResponse.Unfilled;
import com.careerform.quality.dto.response.ReviewSheetsResponse.Sheet;
import com.careerform.quality.dto.response.ReviewSummaryResponse;
import com.careerform.quality.exception.ReviewException;
import com.careerform.quality.exception.ReviewException.Reason;

@DisplayName("검토 대기 목록과 검토 장")
class ReviewSheetsTest {

    private static final String START = "education.university.startDate";
    private static final String GRADE = "languages.languageTest.grade";

    private ReviewScenario scenario = ReviewScenario.loaded();

    @AfterEach
    void close() {
        scenario.close();
    }

    @Test
    @DisplayName("요청 3건이 이틀에 걸쳐 쌓이고 후보 칸이 있으면 검토 대기 목록에 나온다")
    void listsRipeSite() {
        scenario.observe(answers().build());
        scenario.nextDay();
        scenario.observe(answers().build());
        assertThat(scenario.sheets().sheets().sheets()).isEmpty();

        scenario.observe(answers().build());

        assertThat(scenario.sheets().sheets().sheets()).containsExactly(
            new Sheet(SITE, HOST, "https://" + HOST, 3, 2, scenario.today(), 5, ReviewCause.NEW_SITE));
    }

    @Test
    @DisplayName("요청이 하루치뿐이면 검토 대기가 아니고 장도 없다")
    void oneDayIsNotEnough() {
        scenario.observe(answers().build());
        scenario.observe(answers().build());
        scenario.observe(answers().build());

        assertThat(scenario.sheets().sheets().sheets()).isEmpty();
        assertNoSheet(SITE);
    }

    @Test
    @DisplayName("후보 칸이 하나도 없으면 요청이 많아도 검토 대기가 아니다")
    void siteWithoutCandidatesIsNotListed() {
        GenericFieldsRequest unnamedOnly = request(section("career", "경력", "CAREER", text("unnamed", "직무")));
        for (int day = 0; day < 3; day++) {
            scenario.observe(Exchanges.of(unnamedOnly).answered("unnamed", COMPANY, 0.9).complete("career").build());
            scenario.nextDay();
        }

        assertThat(scenario.sheets().sheets().sheets()).isEmpty();
        assertNoSheet(SITE);
    }

    @Test
    @DisplayName("한 번만 보인 칸, 답이 달랐던 칸, 이름이 없는 칸은 장에 나오지 않는다")
    void sheetShowsOnlyCandidates() {
        GenericFieldsRequest wider = request(
            section("career", "경력", "CAREER", text("company", "회사명"), text("department", "부서"),
                text("unnamed", "직무"), text("position", "직위")),
            section("personal", "이름", "PERSONAL", text("name", "성명"), text("birth", "생년월일")),
            section("education", "학력", "EDUCATION", text("school", "학교명")));
        scenario.observe(answers().build());
        scenario.observe(answers().answered("department", null, 0.2).build());
        scenario.nextDay();
        scenario.observe(answers(wider).answered("school", "education.university.schoolName", 0.9)
            .complete("career", "personal", "education").build());

        ReviewSheetResponse sheet = scenario.sheets().sheet(SITE);

        assertThat(signatures(sheet)).containsExactlyInAnyOrder(SIGNATURE.get("company"), SIGNATURE.get("name"),
            SIGNATURE.get("birth"));
        assertThat(sheet.unfilled()).extracting(Unfilled::signature).containsExactly(SIGNATURE.get("position"));
    }

    @Test
    @DisplayName("응답에 나간 답이 있는 칸은 섹션별로 칸 이름, 예시 값, 프로필 항목과 함께 나온다")
    void rowsCarryNameExampleAndAnswer() {
        scenario.ripen();

        ReviewSheetResponse sheet = scenario.sheets().sheet(SITE);

        assertThat(sheet.siteId()).isEqualTo(SITE);
        assertThat(sheet.host()).isEqualTo(HOST);
        assertThat(sheet.link()).isEqualTo("https://" + HOST);
        assertThat(sheet.revision()).matches("[0-9a-f]{64}");
        assertThat(sheet.sections()).extracting(Section::category).containsExactly("CAREER", "PERSONAL");
        assertThat(sheet.sections().get(0).name()).isEqualTo("경력");
        assertThat(sheet.sections().get(0).fields()).containsExactly(
            new Row(SIGNATURE.get("company"), "회사명", "TEXT", "테스트상사", COMPANY, null, null, 3, false, false,
                false, null),
            new Row(SIGNATURE.get("department"), "부서", "TEXT", "정산개발팀", "careers.career.department", null,
                null, 3, true, false, false, null));
        assertThat(sheet.sections().get(1).fields()).containsExactly(
            new Row(SIGNATURE.get("name"), "성명", "TEXT", "홍길동", null, "NAME:KOREAN_FULL_NAME", null, 3, false,
                false, false, null),
            new Row(SIGNATURE.get("birth"), FieldName.of(text("birth", "생년월일")), "TEXT", "1996-03-15",
                "personal.personal.birthDate", null, null, 3, false, false, false, null));
    }

    @Test
    @DisplayName("응답에 나간 답이 무응답인 후보 칸은 채우지 않는 칸으로 따로 나온다")
    void unfilledCandidatesAreSeparate() {
        scenario.ripen();

        ReviewSheetResponse sheet = scenario.sheets().sheet(SITE);

        assertThat(sheet.unfilled()).containsExactly(new Unfilled(SIGNATURE.get("position"), "직위", "TEXT", 3));
        assertThat(signatures(sheet)).doesNotContain(SIGNATURE.get("position"));
    }

    @Test
    @DisplayName("같은 섹션에 이름이 같은 칸, 답이 같은 칸이 더 있으면 표시하고 추론 표시와 날짜 일부의 예시 값을 적는다")
    void flagsSameNameSameAnswerAndInference() {
        GenericFieldsRequest form = request(
            section("education", "학력", "EDUCATION", text("start-year", "입학일"), text("start-month", "입학일")),
            section("language", "어학", "LANGUAGE", text("score", "점수"), text("grade", "등급"),
                text("test", "시험명")));
        Map<String, String> signature = Exchanges.SIGNATURES.of(form);
        for (int day = 0; day < 3; day++) {
            scenario.observe(Exchanges.of(form)
                .ai("start-year", START, null, 0.9)
                .shown("start-year", START, new DatePartBinding(DatePart.YEAR), Inference.PAIRED_DATE)
                .ai("start-month", START, null, 0.9)
                .shown("start-month", START, new DatePartBinding(DatePart.MONTH), Inference.PAIRED_DATE)
                .answered("score", GRADE, 0.9).answered("grade", GRADE, 0.9)
                .answered("test", "languages.languageTest.testName", 0.9)
                .complete("education", "language").build());
            scenario.nextDay();
        }

        ReviewSheetResponse sheet = scenario.sheets().sheet(SITE);

        String admission = FieldName.of(text("start-year", "입학일"));
        assertThat(sheet.sections().get(0).fields()).containsExactly(
            new Row(signature.get("start-year"), admission, "TEXT", "2015", START, "DATE_PART:YEAR", "PAIRED_DATE",
                3, false, true, false, null),
            new Row(signature.get("start-month"), admission, "TEXT", "03", START, "DATE_PART:MONTH", "PAIRED_DATE",
                3, false, true, false, null));
        assertThat(sheet.sections().get(1).fields()).extracting(Row::signature, Row::sameName, Row::sameAnswer)
            .containsExactly(
                tuple(signature.get("score"), false, true),
                tuple(signature.get("grade"), false, true),
                tuple(signature.get("test"), false, false));
    }

    @Test
    @DisplayName("장의 revision은 요청 수와 날짜가 늘어도 그대로이고 장에 나온 칸이나 답이 달라지면 바뀐다")
    void revisionFollowsContentOnly() {
        scenario.ripen();
        String opened = scenario.sheets().sheet(SITE).revision();

        scenario.nextDay();
        scenario.observe(answers().build());

        assertThat(scenario.sheets().sheet(SITE).revision()).isEqualTo(opened);

        scenario.observe(answers().answered("birth", null, 0.3).build());

        assertThat(scenario.sheets().sheet(SITE).revision()).isNotEqualTo(opened);
    }

    @Test
    @DisplayName("정책을 쓰지 않는 host는 관측이 남아 있어도 검토 대기에 나오지 않는다")
    void noPolicyHostIsHidden() {
        scenario.close();
        scenario = ReviewScenario.loaded(HOST);
        scenario.ripen();

        assertThat(scenario.sheets().sheets().sheets()).isEmpty();
        assertThat(scenario.sheets().summary().waitingSites()).isZero();
        assertNoSheet(SITE);
    }

    @Test
    @DisplayName("정책 사본을 아직 올리지 못했으면 조회를 받지 않는다")
    void unavailableUntilCopyIsLoaded() {
        scenario.close();
        scenario = ReviewScenario.notLoaded();

        assertRejected(() -> scenario.sheets().summary(), Reason.NOT_LOADED);
        assertRejected(() -> scenario.sheets().sheets(), Reason.NOT_LOADED);
        assertRejected(() -> scenario.sheets().sheet(SITE), Reason.NOT_LOADED);
        assertRejected(() -> scenario.sheets().policies(), Reason.NOT_LOADED);
    }

    @Test
    @DisplayName("요약은 검토 대기 사이트 수, 정책 수, 최근 7일 칸 가운데 정책이 정한 칸 수를 준다")
    void summaryCountsWaitingPoliciesAndShare() {
        scenario.store().addDaily("2029-12-27", 1_000, 1_000);
        scenario.store().addDaily("2029-12-29", 10, 4);
        scenario.ripen();
        String other = "other.example.test";
        scenario.observe(answers(request(other, "/apply", FORM.sections().toArray(GenericFieldsRequest.Section[]::new)))
            .build());

        ReviewSummaryResponse summary = scenario.sheets().summary();

        assertThat(summary.waitingSites()).isEqualTo(1);
        assertThat(summary.policies()).isZero();
        assertThat(summary.policyShare().days()).isEqualTo(7);
        assertThat(summary.policyShare().decidedByPolicy()).isEqualTo(4);
        assertThat(summary.policyShare().total()).isEqualTo(10 + 6 * 4);
        assertThat(scenario.store().activeObservation(SiteKey.of(other).siteId())).isPresent();
    }

    @Test
    @DisplayName("조회는 저장된 관측과 정책을 바꾸지 않는다")
    void queriesDoNotWrite() {
        scenario.ripen();
        List<Object> before = List.of(scenario.store().allObservations(), scenario.store().allPolicies());

        scenario.sheets().summary();
        scenario.sheets().sheets();
        scenario.sheets().sheet(SITE);
        scenario.sheets().policies();

        assertThat(List.<Object>of(scenario.store().allObservations(), scenario.store().allPolicies()))
            .isEqualTo(before);
    }

    private void assertNoSheet(String siteId) {
        assertRejected(() -> scenario.sheets().sheet(siteId), Reason.NO_SHEET);
    }

    private static void assertRejected(Runnable call, Reason reason) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(ReviewException.class,
            exception -> assertThat(exception.reason()).isEqualTo(reason));
    }

    private static List<String> signatures(ReviewSheetResponse sheet) {
        return sheet.sections().stream().flatMap(section -> section.fields().stream()).map(Row::signature).toList();
    }
}
