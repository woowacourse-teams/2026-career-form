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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.careerform.formanalysis.common.domain.binding.DerivedRecipe;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.generic.field.application.port.Exchange;
import com.careerform.formanalysis.generic.field.application.port.Reasked;
import com.careerform.formanalysis.generic.field.domain.FieldMapping;
import com.careerform.formanalysis.generic.field.domain.binding.NameBinding;
import com.careerform.formanalysis.generic.field.domain.signature.SiteKey;
import com.careerform.formanalysis.generic.field.domain.sitepolicy.SiteDecisions;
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
    /** 표준 양식을 다시 물을 때 공급자에 가는 호출 수. 섹션이 둘이다. */
    public static final int WATCH_CALLS = 2;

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
    private final PolicyWatch watch;
    private final ExecutionLedger ledger;
    private final ObservationRecorder recorder;
    private final RecorderQueue queue = new RecorderQueue(100);
    private final ReviewSheets sheets;
    private final ReviewDecisions decisions;
    private final SiteDeletion deletion;

    private ReviewScenario(List<String> noPolicyHosts) {
        this.copy = new PolicyCopy(store, Exchanges.SIGNATURES, Exchanges.PROFILE_FIELDS, noPolicyHosts);
        this.watch = new PolicyWatch(store, copy, new WatchTurns());
        this.ledger = new ExecutionLedger(store, queue, clock);
        this.recorder = new ObservationRecorder(store, queue, clock, watch, ledger, Exchanges.CATEGORIES);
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

    /** 표준 양식의 답에 이 사이트의 지금 결정을 붙인 요청. 정책이 답한 요청을 흉내 낸다. */
    public Exchanges decided() {
        return decided(FORM);
    }

    /** 같은 사이트의 다른 요청. 스냅숏 식별자만 다른 요청을 만들 때 쓴다. */
    public Exchanges decided(GenericFieldsRequest request) {
        return answers(request).decisions(siteDecisions());
    }

    /** 표준 양식의 사이트에 정책 사본이 지금 내는 결정. */
    public SiteDecisions siteDecisions() {
        return siteDecisions(FORM);
    }

    /** 그 요청의 사이트에 정책 사본이 지금 내는 결정. 칸 매칭이 읽는 길로 읽는다. */
    public SiteDecisions siteDecisions(GenericFieldsRequest request) {
        return copy.lookUp(request).decisions();
    }

    /**
     * 감시가 표준 양식을 AI에 다시 물어 받은 답. 적지 않은 칸은 표준 양식의 답과 같다.
     *
     * @param completeSections 주 공급자가 모든 질문에 답한 섹션
     */
    public static Reasked reasked(Map<String, FieldMapping> changed, Set<String> completeSections) {
        Map<String, FieldMapping> aiSlot = new HashMap<>(answers().build().aiSlot());
        aiSlot.putAll(changed);
        return new Reasked(aiSlot, completeSections, WATCH_CALLS);
    }

    public static Reasked reasked(Map<String, FieldMapping> changed) {
        return reasked(changed, Set.of("career", "personal"));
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

    /** 칸 매칭 서비스처럼 대기열에 넘긴다. 기록과 감시는 기록 스레드가 한다. */
    public void handOff(Exchange exchange) {
        recorder.handOff(exchange);
    }

    /** 넘긴 기록이 모두 끝날 때까지 기다린다. */
    public void drain() throws InterruptedException {
        RecorderQueues.drain(queue);
    }

    public void nextDay() {
        now = now.plus(Duration.ofDays(1));
    }

    public void advance(Duration duration) {
        now = now.plus(duration);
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

    public PolicyWatch watch() {
        return watch;
    }

    public ExecutionLedger ledger() {
        return ledger;
    }

    public ObservationRecorder recorder() {
        return recorder;
    }

    public RecorderQueue queue() {
        return queue;
    }

    public void close() {
        queue.close();
    }
}
