package com.careerform.quality.dto.response;

import java.util.List;

import com.careerform.formanalysis.generic.field.domain.signature.SiteKey;
import com.careerform.quality.domain.review.ReviewCause;
import com.careerform.quality.domain.review.SiteWaiting;

/** 검토를 기다리는 사이트 목록. */
public record ReviewSheetsResponse(List<Sheet> sheets) {

    public ReviewSheetsResponse {
        sheets = List.copyOf(sheets);
    }

    public static ReviewSheetsResponse from(List<SiteWaiting> waiting) {
        return new ReviewSheetsResponse(waiting.stream().map(Sheet::from).toList());
    }

    /**
     * @param link 사이트 첫 화면. 공고 주소에는 지원자를 가리는 값이 섞일 수 있어 host만으로 만든다
     * @param waitingFields 결정을 기다리는 칸 수
     */
    public record Sheet(
        String siteId,
        String host,
        String link,
        long requests,
        int days,
        String lastRequestedOn,
        long waitingFields,
        ReviewCause cause
    ) {

        public static Sheet from(SiteWaiting waiting) {
            SiteKey site = SiteKey.of(waiting.site().host());
            return new Sheet(waiting.site().siteId(), site.host(), site.link(), waiting.site().requests(),
                waiting.site().days(), waiting.site().lastRequestedOn(), waiting.fields(), waiting.cause());
        }
    }
}
