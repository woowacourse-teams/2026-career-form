package com.careerform.quality.dto.response;

import java.util.List;

import com.careerform.formanalysis.generic.field.domain.signature.SiteKey;
import com.careerform.quality.domain.review.ExampleValues;
import com.careerform.quality.domain.review.ReviewAnswer;
import com.careerform.quality.domain.review.ReviewSheet;
import com.careerform.quality.domain.review.SheetRow;
import com.careerform.quality.domain.review.SheetSection;

/**
 * 사이트 한 곳의 검토 장.
 *
 * @param revision 장의 내용을 줄인 해시. 확인할 때 그대로 돌려보낸다
 * @param sections 체크를 두거나 풀 수 있는 줄. 응답에 나간 답이 있는 칸이다
 * @param unfilled 응답에 나간 답이 없던 칸. 확인하면 채우지 않음으로 정해진다
 */
public record ReviewSheetResponse(
    String siteId,
    String host,
    String link,
    String revision,
    List<Section> sections,
    List<Unfilled> unfilled
) {

    public ReviewSheetResponse {
        sections = List.copyOf(sections);
        unfilled = List.copyOf(unfilled);
    }

    public static ReviewSheetResponse of(ReviewSheet sheet, ExampleValues examples) {
        SiteKey site = SiteKey.of(sheet.site().host());
        List<Section> sections = sheet.sections().stream()
            .map(section -> Section.of(section, sheet, examples))
            .toList();
        List<Unfilled> unfilled = sheet.unfilled().stream().map(Unfilled::from).toList();
        return new ReviewSheetResponse(sheet.site().siteId(), site.host(), site.link(), sheet.revision(), sections,
            unfilled);
    }

    public record Section(String category, String name, List<Row> fields) {

        public Section {
            fields = List.copyOf(fields);
        }

        public static Section of(SheetSection section, ReviewSheet sheet, ExampleValues examples) {
            List<Row> fields = section.rows().stream().map(row -> Row.of(row, sheet, examples)).toList();
            return new Section(section.category(), section.name(), fields);
        }
    }

    /**
     * 장의 한 줄. 답은 응답에 나간 답이다.
     *
     * @param exampleValue 그 답으로 채워질 가상 인물의 값
     * @param seen 이 칸이 관측된 요청 수
     * @param lowConfidence 관측된 AI 확신도의 최솟값이 낮았는지
     * @param sameName 같은 섹션에 이름이 같은 칸이 더 있는지
     * @param sameAnswer 같은 섹션에 같은 답이 나가는 칸이 더 있는지
     * @param review 다시 볼 칸일 때 AI가 최근 낸 새 답. 아니면 없다
     */
    public record Row(
        String signature,
        String name,
        String control,
        String exampleValue,
        String profileFieldKey,
        String binding,
        String inference,
        long seen,
        boolean lowConfidence,
        boolean sameName,
        boolean sameAnswer,
        Review review
    ) {

        public static Row of(SheetRow row, ReviewSheet sheet, ExampleValues examples) {
            ReviewAnswer shown = row.shownAnswer();
            return new Row(row.signature(), row.name(), row.control(), examples.exampleOf(shown), shown.key(),
                shown.binding(), shown.inference(), row.seen(), row.lowConfidence(), sheet.sameName(row),
                sheet.sameAnswer(row), Review.of(row.reviewAnswer(), examples));
        }
    }

    /** 감시가 본 AI의 새 답(보정 전)과 그 예시 값. */
    public record Review(String exampleValue, String profileFieldKey, String binding) {

        public static Review of(ReviewAnswer answer, ExampleValues examples) {
            if (answer == null) {
                return null;
            }
            return new Review(examples.exampleOf(answer), answer.key(), answer.binding());
        }
    }

    public record Unfilled(String signature, String name, String control, long seen) {

        public static Unfilled from(SheetRow row) {
            return new Unfilled(row.signature(), row.name(), row.control(), row.seen());
        }
    }
}
