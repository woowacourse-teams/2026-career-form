package com.careerform.formanalysis.generic.field.domain.signature;

import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.labelled;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.text;
import static com.careerform.formanalysis.generic.field.domain.signature.FieldRequests.textWithPlaceholder;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.careerform.formanalysis.common.masking.ProviderSemanticSanitizer;
import com.careerform.formanalysis.generic.field.api.dto.request.GenericFieldsRequest.SemanticSource;

@DisplayName("저장하는 칸 이름과 섹션 이름")
class FieldNameTest {

    @Test
    @DisplayName("칸 이름은 화면 글자가 아니라 정해진 낱말로 바꾼 표현이다")
    void fieldNameIsFixedVocabulary() {
        String name = FieldName.of(text("cand-1", "홍길동 님의 회사명 010-1234-5678"));

        assertThat(name).isEqualTo(ProviderSemanticSanitizer.sanitize("회사명"));
        assertThat(name).doesNotContain("홍길동").doesNotContain("010").doesNotContain("5678");
        assertThat(ProviderSemanticSanitizer.isSanitized(name)).isTrue();
    }

    @Test
    @DisplayName("표시 이름에서 낱말을 찾지 못하면 다른 라벨, 그다음 안내문에서 찾는다")
    void fallsBackToOtherLabelsThenPlaceholder() {
        String company = ProviderSemanticSanitizer.sanitize("회사명");

        assertThat(FieldName.of(labelled("cand-1", "zzz", SemanticSource.ARIA_LABEL, "회사명"))).isEqualTo(company);
        assertThat(FieldName.of(textWithPlaceholder("cand-2", "zzz", "회사명"))).isEqualTo(company);
    }

    @Test
    @DisplayName("정해진 낱말이 하나도 없으면 빈 이름이다")
    void unknownTextHasNoName() {
        assertThat(FieldName.of(text("cand-1", "zzz qqq"))).isEmpty();
        assertThat(FieldName.of(text("cand-2", null))).isEmpty();
    }

    @Test
    @DisplayName("섹션 이름도 정해진 낱말로 바꾸고 없으면 빈 이름이다")
    void sectionNameIsFixedVocabulary() {
        assertThat(FieldName.ofSection("경력 사항 (홍길동)")).isEqualTo(ProviderSemanticSanitizer.sanitize("경력 사항"));
        assertThat(FieldName.ofSection("zzz")).isEmpty();
        assertThat(FieldName.ofSection(null)).isEmpty();
    }
}
