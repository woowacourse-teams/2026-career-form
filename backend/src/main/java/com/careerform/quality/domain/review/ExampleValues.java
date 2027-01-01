package com.careerform.quality.domain.review;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

import com.careerform.formanalysis.common.domain.binding.DerivedRecipe;
import com.careerform.formanalysis.generic.field.domain.binding.Binding;
import com.careerform.formanalysis.generic.field.domain.binding.DatePart;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 검토 화면에 보일 가상 인물의 값. 프로필 항목마다 값이 하나 있고 코드와 함께 배포한다.
 * 화면 글자 원문을 저장하지 않으므로 검토자는 칸 이름과 이 값으로 답이 맞는지 본다.
 */
public final class ExampleValues {

    public static final String RESOURCE = "/quality/review-example-values.json";

    private static final String KOREAN_FAMILY = "personal.personal.koreanFamilyName";
    private static final String KOREAN_GIVEN = "personal.personal.koreanGivenName";
    private static final String HANJA_FAMILY = "personal.personal.hanjaFamilyName";
    private static final String HANJA_GIVEN = "personal.personal.hanjaGivenName";
    private static final String ENGLISH_FAMILY = "personal.personal.englishFamilyName";
    private static final String ENGLISH_GIVEN = "personal.personal.englishGivenName";
    private static final String NONE = "";
    private static final String DATE_SEPARATOR = "-";
    private static final int DATE_PIECES = 3;
    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private final Map<String, String> values;

    private ExampleValues(Map<String, String> values) {
        this.values = Map.copyOf(values);
    }

    public static ExampleValues load() {
        try (InputStream stream = ExampleValues.class.getResourceAsStream(RESOURCE)) {
            require(stream != null, "파일이 없습니다");
            return parse(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
        }
        catch (IOException exception) {
            throw new IllegalStateException("예시 값 표를 읽지 못했습니다: " + RESOURCE, exception);
        }
    }

    public static ExampleValues parse(String json) {
        JsonNode root = read(json);
        require(root.isObject(), "최상위는 객체여야 합니다");
        Map<String, String> values = new LinkedHashMap<>();
        for (Map.Entry<String, JsonNode> entry : root.properties()) {
            require(entry.getValue().isString(), "값은 글자여야 합니다: " + entry.getKey());
            require(!entry.getValue().stringValue().isBlank(), "값이 비었습니다: " + entry.getKey());
            values.put(entry.getKey(), entry.getValue().stringValue());
        }
        return new ExampleValues(values);
    }

    /** 답 하나를 화면에 보일 값으로 바꾼다. 보일 값이 없으면 빈 글자다. */
    public String exampleOf(String profileFieldKey, Binding binding) {
        if (binding == null) {
            return valueOf(profileFieldKey);
        }
        Optional<DerivedRecipe> recipe = binding.nameRecipe();
        if (recipe.isPresent()) {
            return fullName(recipe.get());
        }
        return binding.datePart().map(part -> datePiece(profileFieldKey, part)).orElse(NONE);
    }

    /** 저장된 답 하나를 화면에 보일 값으로 바꾼다. */
    public String exampleOf(ReviewAnswer answer) {
        return exampleOf(answer.key(), answer.toFieldAnswer().binding());
    }

    public Set<String> keys() {
        return new TreeSet<>(values.keySet());
    }

    private String fullName(DerivedRecipe recipe) {
        return switch (recipe) {
            case KOREAN_FULL_NAME -> valueOf(KOREAN_FAMILY) + valueOf(KOREAN_GIVEN);
            case HANJA_FULL_NAME -> valueOf(HANJA_FAMILY) + valueOf(HANJA_GIVEN);
            case ENGLISH_FULL_NAME_GIVEN_FIRST -> spaced(valueOf(ENGLISH_GIVEN), valueOf(ENGLISH_FAMILY));
            case ENGLISH_FULL_NAME_FAMILY_FIRST -> spaced(valueOf(ENGLISH_FAMILY), valueOf(ENGLISH_GIVEN));
            default -> NONE;
        };
    }

    private String datePiece(String profileFieldKey, DatePart part) {
        String[] pieces = valueOf(profileFieldKey).split(DATE_SEPARATOR);
        if (pieces.length != DATE_PIECES) {
            return NONE;
        }
        return pieces[part.ordinal()];
    }

    private String valueOf(String profileFieldKey) {
        if (profileFieldKey == null) {
            return NONE;
        }
        return values.getOrDefault(profileFieldKey, NONE);
    }

    private static String spaced(String first, String second) {
        return (first + " " + second).strip();
    }

    private static JsonNode read(String json) {
        try {
            return MAPPER.readTree(Objects.requireNonNull(json));
        }
        catch (JacksonException exception) {
            throw new IllegalStateException("예시 값 표의 JSON 형식이 잘못됐습니다", exception);
        }
    }

    private static void require(boolean condition, String reason) {
        if (!condition) {
            throw new IllegalStateException("예시 값 표를 읽지 못했습니다: " + reason);
        }
    }
}
