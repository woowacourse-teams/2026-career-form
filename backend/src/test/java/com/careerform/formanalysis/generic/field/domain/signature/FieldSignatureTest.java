package com.careerform.formanalysis.generic.field.domain.signature;

import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.childSection;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.item;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.request;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.rowText;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.section;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.sectionWithItems;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.select;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.text;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.textWithDom;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.textWithPlaceholder;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.common.domain.SectionCategories;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.Section;

@DisplayName("칸 서명")
class FieldSignatureTest {

    private static final String CAREER = "CAREER";

    private final FieldSignatures signatures = new FieldSignatures(new SectionCategories(new ProfileFields()));

    @Test
    @DisplayName("요청의 모든 칸에 64자 해시가 하나씩 생긴다")
    void everyCandidateGetsOneHash() {
        GenericFieldsRequest request = request(
            section("s1", "경력", CAREER, text("a", "회사명"), text("b", "부서")),
            sectionWithItems("s2", "학력", "EDUCATION", item("i1", "school", text("c", "학교명"))));

        Map<String, String> result = signatures.of(request);

        assertThat(result.keySet()).containsExactlyElementsOf(request.fieldCandidateIdsInTraversalOrder());
        assertThat(result.values()).allSatisfy(value -> assertThat(value).matches("[0-9a-f]{64}"));
    }

    @Test
    @DisplayName("요청마다 달라지는 식별자와 주소는 서명을 바꾸지 않는다")
    void requestScopedIdentifiersDoNotChangeSignature() {
        String first = only(request("a.example.test", "/o/1/apply",
            section("section-1", "경력", CAREER, textWithDom("cand-1", "회사명", "dom-1", "name-1", "box-1"))));
        String second = only(request("b.example.test", "/o/2/apply",
            section("section-9", "경력", CAREER, textWithDom("cand-9", "회사명", "dom-9", "name-9", "box-9"))));

        assertThat(second).isEqualTo(first);
    }

    @Test
    @DisplayName("반복 줄의 수와 줄 번호는 서명을 바꾸지 않고, 같은 자리의 칸은 줄마다 서명이 같다")
    void rowCountAndRowIndexDoNotChangeSignature() {
        Map<String, String> twoRows = signatures.of(request(section("s", "경력", CAREER,
            rowText("r0", "회사명", "g-1", 0, 2), rowText("r1", "회사명", "g-1", 1, 2))));
        Map<String, String> threeRows = signatures.of(request(section("s", "경력", CAREER,
            rowText("x0", "회사명", "g-7", 0, 3), rowText("x1", "회사명", "g-7", 1, 3),
            rowText("x2", "회사명", "g-7", 2, 3))));

        assertThat(twoRows.get("r1")).isEqualTo(twoRows.get("r0"));
        assertThat(threeRows.values()).containsOnly(twoRows.get("r0"));
    }

    @Test
    @DisplayName("반복 항목으로 온 줄도 모양이 같으면 같은 자리의 칸끼리 서명이 같다")
    void itemsWithSameShapeShareSignatures() {
        Map<String, String> result = signatures.of(request(sectionWithItems("s", "경력", CAREER,
            item("i1", "career", text("a1", "회사명"), text("b1", "부서")),
            item("i2", "career", text("a2", "회사명"), text("b2", "부서")))));

        assertThat(result.get("a2")).isEqualTo(result.get("a1"));
        assertThat(result.get("b2")).isEqualTo(result.get("b1"));
        assertThat(result.get("b1")).isNotEqualTo(result.get("a1"));
    }

    @Test
    @DisplayName("같은 줄에 생김새가 같은 칸이 둘이면 순번으로 갈린다")
    void sameAppearanceInOneRowIsSplitByOrdinal() {
        Map<String, String> result = signatures.of(request(section("s", "경력", CAREER,
            text("first", "기간"), text("second", "기간"))));
        Map<String, String> again = signatures.of(request(section("s", "경력", CAREER,
            text("p", "기간"), text("q", "기간"))));

        assertThat(result.get("second")).isNotEqualTo(result.get("first"));
        assertThat(again.get("p")).isEqualTo(result.get("first"));
        assertThat(again.get("q")).isEqualTo(result.get("second"));
    }

    @Test
    @DisplayName("칸의 라벨, 안내문, 종류, 선택지가 달라지면 서명이 달라진다")
    void fieldAppearanceChangesSignature() {
        String base = only(request(section("s", "경력", CAREER, text("a", "회사명"))));

        assertThat(only(request(section("s", "경력", CAREER, text("a", "부서"))))).isNotEqualTo(base);
        assertThat(only(request(section("s", "경력", CAREER, textWithPlaceholder("a", "회사명", "직접입력")))))
            .isNotEqualTo(base);
        assertThat(only(request(section("s", "경력", CAREER, select("a", "회사명", "재직", "퇴사")))))
            .isNotEqualTo(base);
        assertThat(only(request(section("s", "경력", CAREER, select("a", "회사명", "재직", "퇴사")))))
            .isNotEqualTo(only(request(section("s", "경력", CAREER, select("a", "회사명", "재직", "휴직")))));
    }

    @Test
    @DisplayName("섹션의 제목, 범주, 상위 섹션의 제목, 기록 종류가 달라지면 서명이 달라진다")
    void sectionContextChangesSignature() {
        String base = only(request(section("s", "경력", CAREER, text("a", "회사명"))));
        Section parent = section("p", "지원서", null);
        Section otherParent = section("p", "추가 정보", null);

        assertThat(only(request(section("s", "프로젝트", CAREER, text("a", "회사명"))))).isNotEqualTo(base);
        assertThat(only(request(section("s", "경력", "PROJECT", text("a", "회사명"))))).isNotEqualTo(base);
        assertThat(only(request(section("s", "경력", "MIXED", text("a", "회사명")))))
            .isNotEqualTo(only(request(section("s", "경력", "ABSTAIN", text("a", "회사명")))));
        String underParent = signatures.of(request(parent,
            childSection("s", "p", "경력", CAREER, null, text("a", "회사명")))).get("a");
        assertThat(underParent).isNotEqualTo(base);
        assertThat(signatures.of(request(otherParent,
            childSection("s", "p", "경력", CAREER, null, text("a", "회사명")))).get("a")).isNotEqualTo(underParent);
        assertThat(signatures.of(request(parent,
            childSection("s", "p", "경력", CAREER, "career", text("a", "회사명")))).get("a")).isNotEqualTo(underParent);
    }

    @Test
    @DisplayName("같은 섹션의 다른 칸이 달라지면 섹션의 모양이 달라져 서명이 달라진다")
    void sectionShapeChangesSignature() {
        Map<String, String> withDepartment = signatures.of(request(section("s", "경력", CAREER,
            text("a", "회사명"), text("b", "부서"))));
        Map<String, String> withPosition = signatures.of(request(section("s", "경력", CAREER,
            text("a", "회사명"), text("b", "직위"))));

        assertThat(withPosition.get("a")).isNotEqualTo(withDepartment.get("a"));
    }

    @Test
    @DisplayName("다른 섹션의 칸이 달라져도 서명은 그대로다")
    void otherSectionsDoNotChangeSignature() {
        String alone = only(request(section("s", "경력", CAREER, text("a", "회사명"))));
        Map<String, String> withOther = signatures.of(request(section("s", "경력", CAREER, text("a", "회사명")),
            section("t", "학력", "EDUCATION", text("z", "학교명"))));

        assertThat(withOther.get("a")).isEqualTo(alone);
    }

    @Test
    @DisplayName("서명의 재료가 바뀌면 저장된 정책과 어긋나므로 고정 값으로 알아챈다")
    void signatureMaterialIsPinned() {
        String pinned = only(request(section("s", "경력", CAREER, text("a", "회사명"))));

        assertThat(pinned).isEqualTo("921591d3ec86843941a76b4484eae3d8b4ac678610987cd83fd2ec94efba0094");
    }

    private String only(GenericFieldsRequest request) {
        Map<String, String> result = signatures.of(request);
        assertThat(result).hasSize(1);
        return result.values().iterator().next();
    }
}
