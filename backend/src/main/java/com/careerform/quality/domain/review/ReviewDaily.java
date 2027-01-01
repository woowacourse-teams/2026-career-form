package com.careerform.quality.domain.review;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * 날짜(한국 시간)별 칸 매칭 집계.
 *
 * @param day `yyyy-MM-dd`
 * @param fields 칸 매칭 요청에 들어온 칸 수
 * @param decided 그 가운데 정책이 정한 칸 수
 */
@Document("quality_review_daily")
public record ReviewDaily(@Id String day, long fields, long decided) {

    public static ReviewDaily of(String day, long fields, long decided) {
        return new ReviewDaily(day, fields, decided);
    }
}
