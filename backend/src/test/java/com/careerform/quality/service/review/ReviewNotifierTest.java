package com.careerform.quality.service.review;

import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.request;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.section;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.text;
import static com.careerform.quality.service.review.ReviewScenario.COMPANY;
import static com.careerform.quality.service.review.ReviewScenario.DEPARTMENT;
import static com.careerform.quality.service.review.ReviewScenario.HOST;
import static com.careerform.quality.service.review.ReviewScenario.SITE;
import static com.careerform.quality.service.review.ReviewScenario.reasked;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.generic.field.domain.FieldMapping;
import com.careerform.formanalysis.generic.field.domain.signature.SiteKey;
import com.careerform.quality.client.QualityDiscord.Result;
import com.careerform.quality.client.QualityDiscord.Sender;
import com.careerform.quality.client.QualityDiscord.Status;
import com.careerform.quality.domain.review.NotifiedMark;
import com.careerform.quality.domain.review.SiteObservation;
import com.careerform.quality.dto.request.ReviewDecisionRequest;

@DisplayName("검토 대기 알림")
class ReviewNotifierTest {

    private static final String MANAGEMENT_URL = "https://quality.example.test/quality/";
    private static final String OTHER_HOST = "jobs.example.test";
    private static final GenericFieldsRequest SCHOOL_FORM = request(
        section("education", "학력", "EDUCATION", text("school", "학교명")));

    private final List<String> sent = new ArrayList<>();
    private Status answer = Status.SENT;
    private Runnable whileSending = () -> { };
    private final Sender discord = message -> {
        sent.add(message);
        whileSending.run();
        return Result.of(answer, answer == Status.SENT ? "123456789" : null);
    };

    private ReviewScenario scenario = ReviewScenario.loaded();

    @AfterEach
    void stop() {
        scenario.close();
    }

    @Test
    @DisplayName("아직 알리지 않은 검토 대기 사이트가 있으면 메시지 하나를 보낸다")
    void notifiesWaitingSiteOnce() {
        scenario.ripen();

        notifier().notifyWaiting();

        assertThat(sent).containsExactly(
            "범용 칸 매칭 결과를 검토할 사이트가 1곳 있습니다.\nhttps://quality.example.test/quality/review/");
    }

    @Test
    @DisplayName("메시지에는 고정 문구, 검토 대기 중인 전체 사이트 수, 검토 페이지 링크만 있다")
    void messageHasNoSiteOrFieldDetails() {
        scenario.ripen();
        ripen(OTHER_HOST);

        notifier().notifyWaiting();

        assertThat(sent).singleElement().satisfies(message -> {
            assertThat(message).contains("2곳", MANAGEMENT_URL + "review/");
            assertThat(message).doesNotContain(HOST, OTHER_HOST, SITE, "회사명", "부서", COMPANY, DEPARTMENT);
        });
    }

    @Test
    @DisplayName("검토 대기인 사이트가 없으면 보내지 않는다")
    void sendsNothingWithoutWaitingSite() {
        scenario.observe(ReviewScenario.answers().build());

        notifier().notifyWaiting();

        assertThat(sent).isEmpty();
    }

    @Test
    @DisplayName("전송이 성공하면 전송 전에 읽은 사이트 세대와 결정 버전을 알린 표시로 적고 다시 보내지 않는다")
    void marksNotifiedSitesAndDoesNotRepeat() {
        scenario.ripen();

        notifier().notifyWaiting();
        notifier().notifyWaiting();

        assertThat(observation().notified()).isEqualTo(NotifiedMark.of(observation().generation(), 0));
        assertThat(sent).hasSize(1);
    }

    @Test
    @DisplayName("이미 알린 사이트에 후보 칸이 더 쌓여도 사람이 확인하기 전에는 다시 알리지 않는다")
    void moreCandidatesBeforeDecisionDoNotNotifyAgain() {
        scenario.ripen();
        notifier().notifyWaiting();

        observeSchoolTwice();
        notifier().notifyWaiting();

        assertThat(sent).hasSize(1);
    }

    @Test
    @DisplayName("확인한 뒤 새 후보 칸으로 다시 검토 대기가 된 사이트는 다시 알린다")
    void newCandidateAfterDecisionNotifiesAgain() {
        scenario.ripen();
        notifier().notifyWaiting();
        decide();
        notifier().notifyWaiting();
        int afterDecision = sent.size();

        observeSchoolTwice();
        notifier().notifyWaiting();
        notifier().notifyWaiting();

        assertThat(afterDecision).isEqualTo(1);
        assertThat(sent).hasSize(2);
        assertThat(observation().notified()).isEqualTo(NotifiedMark.of(observation().generation(), 1));
    }

    @Test
    @DisplayName("통과시킨 칸에 다시 보기가 붙으면 다시 알린다")
    void reviewAttachedByWatchNotifiesAgain() {
        scenario.ripen();
        notifier().notifyWaiting();
        decide();

        attachReviewByWatch();
        notifier().notifyWaiting();
        notifier().notifyWaiting();

        assertThat(sent).hasSize(2);
        assertThat(observation().notified()).isEqualTo(NotifiedMark.of(observation().generation(), 2));
    }

    @Test
    @DisplayName("새로 알릴 사이트가 하나라도 있으면 메시지는 하나이고 수는 검토 대기 전체다")
    void oneMessageCountsEveryWaitingSite() {
        scenario.ripen();
        notifier().notifyWaiting();

        ripen(OTHER_HOST);
        notifier().notifyWaiting();

        assertThat(sent).hasSize(2);
        assertThat(sent.getLast()).startsWith("범용 칸 매칭 결과를 검토할 사이트가 2곳 있습니다.");
    }

    @ParameterizedTest
    @EnumSource(value = Status.class, names = {"UNKNOWN", "REJECTED"})
    @DisplayName("전송이 성공하지 않으면 알린 표시를 하지 않아 다음 작업이 다시 보낸다")
    void failedSendIsRetriedNextTime(Status failure) {
        scenario.ripen();
        answer = failure;

        notifier().notifyWaiting();
        NotifiedMark afterFailure = observation().notified();
        answer = Status.SENT;
        notifier().notifyWaiting();

        assertThat(afterFailure).isNull();
        assertThat(sent).hasSize(2);
        assertThat(observation().notified()).isNotNull();
    }

    @Test
    @DisplayName("전송하는 사이 결정 버전이 오르면 알린 표시가 지금 값과 달라 다음 작업이 다시 알린다")
    void changeWhileSendingIsNotifiedNextTime() {
        scenario.ripen();
        decide();
        observeSchoolTwice();
        whileSending = this::attachReviewByWatch;

        notifier().notifyWaiting();
        whileSending = () -> { };
        NotifiedMark afterFirst = observation().notified();
        notifier().notifyWaiting();

        assertThat(afterFirst).isEqualTo(NotifiedMark.of(observation().generation(), 1));
        assertThat(sent).hasSize(2);
        assertThat(observation().notified()).isEqualTo(NotifiedMark.of(observation().generation(), 2));
    }

    @Test
    @DisplayName("알린 표시를 적을 때 관측 쓰기와 어긋나면 다시 읽어 적는다")
    void markIsRetriedAfterConflictingObservationWrite() {
        scenario.ripen();
        scenario.store().conflictObservationWrites(2);

        notifier().notifyWaiting();

        assertThat(observation().notified()).isEqualTo(NotifiedMark.of(observation().generation(), 0));
    }

    @Test
    @DisplayName("지웠다가 다시 쌓여 검토 대기가 된 사이트는 새 세대로 다시 알린다")
    void siteCollectedAgainAfterDeletionIsNotified() {
        scenario.ripen();
        notifier().notifyWaiting();
        scenario.deletion().delete(SITE);
        notifier().notifyWaiting();
        int afterDeletion = sent.size();

        scenario.ripen();
        notifier().notifyWaiting();

        assertThat(afterDeletion).isEqualTo(1);
        assertThat(sent).hasSize(2);
        assertThat(observation().notified()).isEqualTo(NotifiedMark.of(2, 0));
    }

    @Test
    @DisplayName("정책을 쓰지 않는 host는 검토 대기로 세지 않고 알리지 않는다")
    void noPolicyHostIsNotNotified() {
        scenario.close();
        scenario = ReviewScenario.loaded(HOST);
        scenario.ripen();

        notifier().notifyWaiting();

        assertThat(sent).isEmpty();
    }

    @Test
    @DisplayName("Discord 스위치가 꺼져 있거나 웹훅이 없어 전송기가 없으면 저장소도 읽지 않고 건너뛴다")
    void withoutSenderNothingHappens() {
        scenario.ripen();
        scenario.store().unavailable(true);
        ReviewNotifier notifier = new ReviewNotifier(scenario.store(), scenario.copy(), scenario.sheets(),
            Optional.empty(), "");

        assertThatCode(notifier::notifyWaiting).doesNotThrowAnyException();

        scenario.store().unavailable(false);
        assertThat(observation().notified()).isNull();
    }

    @Test
    @DisplayName("정책 사본을 한 번도 올리지 못한 동안에는 알리지 않는다")
    void notLoadedCopySkipsNotification() {
        scenario.close();
        scenario = ReviewScenario.notLoaded();
        for (int request = 0; request < 3; request++) {
            scenario.observe(ReviewScenario.answers().build());
            scenario.nextDay();
        }

        notifier().notifyWaiting();

        assertThat(sent).isEmpty();
    }

    @Test
    @DisplayName("저장소를 읽지 못하면 주기 작업은 예외 없이 넘어가고 다음 차례에 알린다")
    void scheduleSurvivesUnavailableStore() {
        scenario.ripen();
        ReviewSchedule schedule = new ReviewSchedule(scenario.copy(), notifier());
        scenario.store().unavailable(true);

        assertThatCode(schedule::notifyWaiting).doesNotThrowAnyException();
        scenario.store().unavailable(false);
        schedule.notifyWaiting();

        assertThat(sent).hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "https://quality.example.test/", "https://quality.example.test/quality/?next=x",
        "ftp://quality.example.test/quality/"})
    @DisplayName("전송기가 있는데 관리 주소가 검토 페이지 링크를 만들 수 없는 모양이면 시작할 때 거절한다")
    void rejectsManagementUrlThatCannotLinkToThePage(String managementUrl) {
        assertThatThrownBy(() -> new ReviewNotifier(scenario.store(), scenario.copy(), scenario.sheets(),
            Optional.of(discord), managementUrl)).isInstanceOf(IllegalArgumentException.class);
    }

    private ReviewNotifier notifier() {
        return new ReviewNotifier(scenario.store(), scenario.copy(), scenario.sheets(), Optional.of(discord),
            MANAGEMENT_URL);
    }

    /** 다른 host의 요청 3건을 이틀에 걸쳐 쌓아 검토 대기로 만든다. */
    private void ripen(String host) {
        GenericFieldsRequest form = request(host, "/apply",
            section("career", "경력", "CAREER", text("company", "회사명")));
        for (int request = 0; request < 3; request++) {
            scenario.observe(Exchanges.of(form).answered("company", COMPANY, 0.9).complete("career").build());
            scenario.nextDay();
        }
        assertThat(scenario.store().activeObservation(SiteKey.of(host).siteId())).isPresent();
    }

    /** 정책에 없는 칸이 같은 답으로 두 번 보여 새 후보 칸이 된다. */
    private void observeSchoolTwice() {
        for (int request = 0; request < 2; request++) {
            scenario.observe(Exchanges.of(SCHOOL_FORM).answered("school", COMPANY, 0.9).complete("education")
                .decisions(scenario.copy().decisionsOf(SITE)).build());
        }
    }

    private void decide() {
        scenario.decisions().decide(SITE,
            new ReviewDecisionRequest(scenario.sheets().sheet(SITE).revision(), List.of()));
    }

    /** 감시가 회사명 칸에서 연속 두 번 다른 답을 봐 다시 보기를 붙인다. 결정 버전이 오른다. */
    private void attachReviewByWatch() {
        Map<String, FieldMapping> differs = Map.of("company", new FieldMapping(DEPARTMENT, 0.9, true, null));
        for (int turn = 0; turn < 2; turn++) {
            new PolicyWatch(scenario.store(), scenario.copy(), new WatchTurns())
                .watch(scenario.decided().reask(() -> reasked(differs)).build());
        }
    }

    private SiteObservation observation() {
        return scenario.store().activeObservation(SITE).orElseThrow();
    }
}
