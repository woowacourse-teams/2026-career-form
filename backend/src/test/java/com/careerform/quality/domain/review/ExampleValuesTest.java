package com.careerform.quality.domain.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map.Entry;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.careerform.formanalysis.common.domain.ProfileFields;
import com.careerform.formanalysis.common.domain.binding.DerivedRecipe;
import com.careerform.formanalysis.generic.field.domain.binding.DatePart;
import com.careerform.formanalysis.generic.field.domain.binding.DatePartBinding;
import com.careerform.formanalysis.generic.field.domain.binding.NameBinding;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@DisplayName("검토 화면용 예시 값 표")
class ExampleValuesTest {

    private static final String BUNDLED_TABLE = "/quality/review-example-values.json";
    private static final String START_DATE = "education.university.startDate";
    private static final String SAMPLE = """
        {
          "personal.personal.koreanFamilyName": "가",
          "personal.personal.koreanGivenName": "나다",
          "personal.personal.hanjaFamilyName": "甲",
          "personal.personal.hanjaGivenName": "乙丙",
          "personal.personal.englishFamilyName": "Ga",
          "personal.personal.englishGivenName": "Nada",
          "education.university.startDate": "2015-03-02",
          "careers.career.companyName": "예시상사"
        }
        """;

    private final ExampleValues sample = ExampleValues.parse(SAMPLE);

    @Test
    @DisplayName("저장소의 표에는 백엔드 프로필 항목 126개의 값이 모두 있다")
    void bundledTableCoversEveryProfileField() {
        ExampleValues values = ExampleValues.load();
        ProfileFields fields = new ProfileFields();

        assertThat(fields.keys()).hasSize(126);
        assertThat(fields.keys()).allSatisfy(key -> assertThat(values.exampleOf(key, null)).as(key).isNotBlank());
    }

    @Test
    @DisplayName("저장소의 표에는 프로필 항목이 아닌 키가 없다")
    void bundledTableHasNoUnknownKey() throws IOException {
        try (InputStream stream = ExampleValues.class.getResourceAsStream(BUNDLED_TABLE)) {
            JsonNode table = JsonMapper.builder().build().readTree(stream);

            assertThat(table.properties()).extracting(Entry::getKey)
                .containsExactlyInAnyOrderElementsOf(new ProfileFields().keys());
        }
    }

    @Test
    @DisplayName("프로필 항목만 있는 답은 표의 값 그대로다")
    void plainAnswerUsesTableValue() {
        assertThat(sample.exampleOf("careers.career.companyName", null)).isEqualTo("예시상사");
    }

    @Test
    @DisplayName("국문과 한자 성명은 성과 이름을 붙여 잇는다")
    void koreanAndHanjaFullNameJoinWithoutSeparator() {
        assertThat(sample.exampleOf(null, new NameBinding(DerivedRecipe.KOREAN_FULL_NAME))).isEqualTo("가나다");
        assertThat(sample.exampleOf(null, new NameBinding(DerivedRecipe.HANJA_FULL_NAME))).isEqualTo("甲乙丙");
    }

    @Test
    @DisplayName("영문 성명은 조합 방식의 순서대로 띄어 잇는다")
    void englishFullNameFollowsRecipeOrder() {
        assertThat(sample.exampleOf(null, new NameBinding(DerivedRecipe.ENGLISH_FULL_NAME_GIVEN_FIRST)))
            .isEqualTo("Nada Ga");
        assertThat(sample.exampleOf(null, new NameBinding(DerivedRecipe.ENGLISH_FULL_NAME_FAMILY_FIRST)))
            .isEqualTo("Ga Nada");
    }

    @Test
    @DisplayName("날짜의 일부는 그 날짜 값에서 연, 월, 일을 뽑는다")
    void datePartTakesPieceOfDateValue() {
        assertThat(sample.exampleOf(START_DATE, new DatePartBinding(DatePart.YEAR))).isEqualTo("2015");
        assertThat(sample.exampleOf(START_DATE, new DatePartBinding(DatePart.MONTH))).isEqualTo("03");
        assertThat(sample.exampleOf(START_DATE, new DatePartBinding(DatePart.DAY))).isEqualTo("02");
    }

    @Test
    @DisplayName("표에 없는 항목, 답이 없는 칸, 이름이 아닌 조합 방식은 빈 값이다")
    void unknownAnswerHasNoExample() {
        assertThat(sample.exampleOf("careers.career.department", null)).isEmpty();
        assertThat(sample.exampleOf(null, null)).isEmpty();
        assertThat(sample.exampleOf(null, new NameBinding(DerivedRecipe.BOOLEAN_YN))).isEmpty();
        assertThat(sample.exampleOf("careers.career.companyName", new DatePartBinding(DatePart.YEAR))).isEmpty();
    }

    @Test
    @DisplayName("값이 글자가 아니거나 비어 있는 표는 읽지 않는다")
    void malformedTableIsRejected() {
        assertThatThrownBy(() -> ExampleValues.parse("[]")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> ExampleValues.parse("{\"a.b.c\": 1}")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> ExampleValues.parse("{\"a.b.c\": \" \"}")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> ExampleValues.parse("{")).isInstanceOf(IllegalStateException.class);
    }
}
