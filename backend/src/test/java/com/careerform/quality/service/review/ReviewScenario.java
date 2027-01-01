package com.careerform.quality.service.review;

import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.request;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.section;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.text;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import com.careerform.formanalysis.common.domain.binding.DerivedRecipe;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.generic.field.application.port.Exchange;
import com.careerform.formanalysis.generic.field.domain.binding.NameBinding;
import com.careerform.formanalysis.generic.field.domain.signature.SiteKey;
import com.careerform.quality.domain.review.ExampleValues;
import com.careerform.quality.repository.review.InMemoryReviewStore;

/**
 * 테스트에서 검토 흐름을 짧게 만든다. 메모리 저장소, 정책 사본, 움직이는 시계를 묶고
 * 요청을 관측에 쌓는 일을 기록 스레드 없이 바로 한다. 값은 모두 가짜다.
 */
public final class ReviewScenario {

    public static final String HOST = "careers.example.test";
    public static final String SITE = SiteKey.of(HOST).siteId();
    public static final String COMPANY = "careers.career.companyName";
    public static final String DEPARTMENT = "careers.career.department";
    public static final String POSITION = "careers.career.position";
    public static final String BIRTH = "personal.personal.birthDate";
    public static final NameBinding FULL_NAME = new NameBinding(DerivedRecipe.KOREAN_FULL_NAME);

    /** 회사명, 부서(확신도 낮음), 이름 없는 칸, 답이 없는 직위, 성명(이름 조합), 생년월일이 있는 양식. */
    public static final GenericFieldsRequest FORM = request(
        section("career", "경력", "CAREER", text("company", "회사명"), text("department", "부서"),
            text("unnamed", "직무"), text("position", "직위")),
        section("personal", "이름", "PERSONAL", text("name", "성명"), text("birth", "생년월일")));
    public static final Map<String, String> SIGNATURE = Exchanges.SIGNATURES.of(FORM);

    /** 한국 시간으로 2030-01-03 12:00이다. */
    private Instant now = Instant.parse("2030-01-03T03:00:00Z");
    private final Clock clock = new Clock() {
        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(now, zone);
        }

        @Override
        public Instant instant() {
            return now;
        }
    };
    private final InMemoryReviewStore store = new InMemoryReviewStore();
    private final PolicyCopy copy;
    private final ObservationRecorder recorder;
    private final RecorderQueue queue = new RecorderQueue(100);
    private final ReviewSheets sheets;
    private final ReviewDecisions decisions;
    private final SiteDeletion deletion;

    private ReviewScenario(List<String> noPolicyHosts) {
        this.copy = new PolicyCopy(store, Exchanges.SIGNATURES, noPolicyHosts);
        this.recorder = new ObservationRecorder(store, queue, clock);
        this.sheets = new ReviewSheets(store, copy, ExampleValues.load(), clock);
        this.decisions = new ReviewDecisions(store, copy, sheets, clock);
        this.deletion = new SiteDeletion(store, copy, clock);
    }

    /** 정책 사본을 올린 상태로 시작한다. */
    public static ReviewScenario loaded(String... noPolicyHosts) {
        ReviewScenario scenario = new ReviewScenario(List.of(noPolicyHosts));
        scenario.copy.refresh();
        return scenario;
    }

    /** 정책 사본을 아직 한 번도 올리지 못한 상태로 시작한다. */
    public static ReviewScenario notLoaded() {
        return new ReviewScenario(List.of());
    }

    /** 표준 양식의 답. 요청마다 같은 답이 나온다. */
    public static Exchanges answers() {
        return answers(FORM);
    }

    public static Exchanges answers(GenericFieldsRequest request) {
        return Exchanges.of(request)
            .answered("company", COMPANY, 0.91)
            .answered("department", DEPARTMENT, 0.7)
            .answered("unnamed", POSITION, 0.9)
            .answered("position", null, 0.4)
            .ai("name", null, FULL_NAME, 1.0).shown("name", null, FULL_NAME, null)
            .answered("birth", BIRTH, 0.95)
            .complete("career", "personal");
    }

    /** 표준 양식의 요청 3건을 이틀에 걸쳐 쌓아 검토 대기로 만든다. */
    public ReviewScenario ripen() {
        observe(answers().build());
        observe(answers().build());
        nextDay();
        observe(answers().build());
        return this;
    }

    public void observe(Exchange exchange) {
        recorder.record(exchange);
    }

    public void nextDay() {
        now = now.plus(Duration.ofDays(1));
    }

    public String today() {
        return LocalDate.ofInstant(now, ZoneId.of("Asia/Seoul")).toString();
    }

    public InMemoryReviewStore store() {
        return store;
    }

    public PolicyCopy copy() {
        return copy;
    }

    public Clock clock() {
        return clock;
    }

    public ReviewSheets sheets() {
        return sheets;
    }

    public ReviewDecisions decisions() {
        return decisions;
    }

    public SiteDeletion deletion() {
        return deletion;
    }

    public void close() {
        queue.close();
    }
}
