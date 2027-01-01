package com.careerform.quality.service.review;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.FieldCandidate;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.FormControl;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.FormElement;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Option;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Section;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Site;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Visibility;
import com.careerform.formanalysis.generic.field.domain.signature.SiteKey;
import com.careerform.quality.domain.review.SiteObservation;
import com.careerform.quality.repository.review.InMemoryReviewStore;

@DisplayName("관측에 저장하는 값")
class ObservationPrivacyTest {

    private static final String HOST = "careers.example.test";
    private static final String PRIVATE_TEXT = "SYNTHETIC_PRIVATE_8421";
    private static final GenericFieldsRequest REQUEST = new GenericFieldsRequest(2, "snapshot-" + PRIVATE_TEXT,
        new Site(HOST, "/jobs/" + PRIVATE_TEXT + "/apply"),
        List.of(new Section("section-" + PRIVATE_TEXT, null, "경력 " + PRIVATE_TEXT, List.of(
            new FieldCandidate("candidate-" + PRIVATE_TEXT, FormElement.SELECT, FormControl.SELECT,
                Visibility.VISIBLE, "회사명 " + PRIVATE_TEXT, "dom-id-" + PRIVATE_TEXT, "dom-name-" + PRIVATE_TEXT,
                "placeholder " + PRIVATE_TEXT, null, null, null,
                List.of(new Option("option-" + PRIVATE_TEXT, "선택지 " + PRIVATE_TEXT, null)), null,
                "container-" + PRIVATE_TEXT)), null, "CAREER", null)));

    @Test
    @DisplayName("화면 글자 원문, 요청 식별자, 칸 식별자, 공고 주소, DOM 이름은 저장하지 않는다")
    void storesNoRawTextOrIdentifiers() {
        SiteObservation stored = recorded(REQUEST);

        assertThat(stored.fields()).singleElement().satisfies(field -> {
            assertThat(field.name()).isEqualTo("회사명");
            assertThat(field.sectionName()).isEqualTo("경력");
            assertThat(field.category()).isEqualTo("CAREER");
            assertThat(field.signature()).matches("[0-9a-f]{64}");
        });
        assertThat(stored.toString())
            .doesNotContain(PRIVATE_TEXT)
            .doesNotContain("snapshot-", "candidate-", "/jobs/", "dom-id-", "dom-name-", "placeholder",
                "option-", "선택지", "container-", "section-");
    }

    @Test
    @DisplayName("섹션 범주는 정해진 범주 이름만 저장하고, 그 밖의 글자는 NONE으로 적는다")
    void storesOnlyKnownSectionCategories() {
        Section original = REQUEST.sections().getFirst();
        Section unknownCategory = new Section(original.sectionId(), null, original.displayName(), original.fields(),
            null, "범주 " + PRIVATE_TEXT, null);

        SiteObservation stored = recorded(new GenericFieldsRequest(2, REQUEST.snapshotId(), REQUEST.site(),
            List.of(unknownCategory)));

        assertThat(stored.fields()).singleElement()
            .satisfies(field -> assertThat(field.category()).isEqualTo("NONE"));
        assertThat(stored.toString()).doesNotContain(PRIVATE_TEXT);
    }

    /** 요청 하나를 기록기에 넣어 저장된 관측을 돌려준다. 일별 집계에도 글자가 남지 않는지 함께 본다. */
    private static SiteObservation recorded(GenericFieldsRequest request) {
        InMemoryReviewStore store = new InMemoryReviewStore();
        try (RecorderQueue queue = new RecorderQueue(100)) {
            ObservationRecorder recorder = new ObservationRecorder(store, queue,
                Clock.fixed(Instant.parse("2030-01-03T00:00:00Z"), ZoneOffset.UTC), PolicyWatches.of(store),
                ExecutionLedgers.idle(), Exchanges.CATEGORIES);

            recorder.record(Exchanges.of(request)
                .answered("candidate-" + PRIVATE_TEXT, "careers.career.companyName", 0.9)
                .complete("section-" + PRIVATE_TEXT).build());
        }
        assertThat(store.dailySince("2000-01-01").toString()).doesNotContain(PRIVATE_TEXT);
        return store.activeObservation(SiteKey.of(HOST).siteId()).orElseThrow();
    }
}
