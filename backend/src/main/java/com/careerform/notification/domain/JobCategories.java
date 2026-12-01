package com.careerform.notification.domain;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 공고와 구독이 고르는 직무 분류 정본. 기동 시 classpath의 JSON을 읽어 코드 형식·유일성과 라벨을 검증하고 실패하면 예외로 기동을 막는다. */
public final class JobCategories {
    public static final String RESOURCE = "/notification/job-categories-v1.json";
    static final int MAX_LABEL_LENGTH = 40;
    /**
     * 분류 전체 소분류 수 상한. 공고는 분류 전체를 한 번에 고를 수 있어야 하므로(대기업 공채) 공고 roles 상한이 따로 없고 이 값이 상한이 된다.
     * 65자 코드를 이 개수만큼 실은 푸시 payload가 평문 3,900바이트 안에 드는 것을 PushPayloadTest가 보장하므로, 값을 올릴 때는 그 테스트를 함께 본다.
     */
    static final int MAX_ROLES = 30;
    /** 분류 전체를 고른 공고의 라벨. */
    public static final String ALL_ROLES_LABEL = "전체 직무";
    /** 라벨 구분자 가운뎃점(U+00B7). 앞뒤 공백 없이 잇는다. */
    public static final String LABEL_SEPARATOR = "·";
    private static final Pattern CODE = Pattern.compile("[A-Z][A-Z0-9_]{0,31}");
    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private final int version;
    private final List<Category> categories;
    private final Map<String, String> roleLabels;

    private JobCategories(int version, List<Category> categories, Map<String, String> roleLabels) {
        this.version = version;
        this.categories = List.copyOf(categories);
        this.roleLabels = Map.copyOf(roleLabels);
    }

    /** 대분류: 코드, 라벨, 소분류 목록. */
    public record Category(String code, String label, List<Role> roles) {
        public Category {
            roles = List.copyOf(roles);
        }
    }

    /** 소분류: `<대분류 코드>.<소분류 코드>` 형식의 코드와 라벨. */
    public record Role(String code, String label) {
        public static Role of(String code, String label) {
            return new Role(code, label);
        }
    }

    public static JobCategories load() {
        try (InputStream stream = JobCategories.class.getResourceAsStream(RESOURCE)) {
            if (stream == null) { throw new IllegalStateException("Job categories resource is missing: " + RESOURCE); }
            return parse(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException exception) {
            throw new IllegalStateException("Job categories resource is unreadable: " + RESOURCE, exception);
        }
    }

    public static JobCategories parse(String json) {
        JsonNode root;
        try {
            root = MAPPER.readTree(Objects.requireNonNull(json));
        } catch (JacksonException exception) {
            throw new IllegalStateException("Job categories JSON is malformed", exception);
        }
        if (!root.isObject()) { throw new IllegalStateException("Job categories root must be an object"); }
        JsonNode version = root.path("version");
        if (!version.isIntegralNumber() || !version.canConvertToInt() || version.intValue() < 1) {
            throw new IllegalStateException("Job categories version must be an integer of 1 or more");
        }
        JsonNode categoryNodes = root.path("categories");
        if (!categoryNodes.isArray() || categoryNodes.isEmpty()) {
            throw new IllegalStateException("Job categories must have at least one category");
        }
        HashSet<String> codes = new HashSet<String>();
        LinkedHashMap<String, String> roleLabels = new LinkedHashMap<String, String>();
        ArrayList<Category> categories = new ArrayList<Category>();
        for (JsonNode categoryNode : categoryNodes) {
            String code = text(categoryNode, "code", "category");
            if (!CODE.matcher(code).matches()) { throw new IllegalStateException("Category code has an invalid format: " + code); }
            if (!codes.add(code)) { throw new IllegalStateException("Duplicate code: " + code); }
            JsonNode roleNodes = categoryNode.path("roles");
            if (!roleNodes.isArray() || roleNodes.isEmpty()) {
                throw new IllegalStateException("Category must have at least one role: " + code);
            }
            ArrayList<Role> roles = new ArrayList<Role>();
            for (JsonNode roleNode : roleNodes) {
                String roleCode = text(roleNode, "code", "role of " + code);
                if (!roleCode.startsWith(code + ".") || !CODE.matcher(roleCode.substring(code.length() + 1)).matches()) {
                    throw new IllegalStateException("Role code must be <" + code + ">.<code>: " + roleCode);
                }
                if (!codes.add(roleCode)) { throw new IllegalStateException("Duplicate code: " + roleCode); }
                Role role = new Role(roleCode, label(roleNode, roleCode));
                roles.add(role);
                roleLabels.put(roleCode, role.label());
            }
            categories.add(new Category(code, label(categoryNode, code), roles));
        }
        if (roleLabels.size() > MAX_ROLES) {
            throw new IllegalStateException("Job categories must have at most " + MAX_ROLES + " roles in total: " + roleLabels.size());
        }
        return new JobCategories(version.intValue(), categories, roleLabels);
    }

    public int version() { return version; }

    public List<Category> categories() { return categories; }

    public boolean containsRole(String code) { return code != null && roleLabels.containsKey(code); }

    public Optional<String> roleLabel(String code) { return code == null ? Optional.empty() : Optional.ofNullable(roleLabels.get(code)); }

    /** 소분류 전체 수. */
    public int roleCount() { return roleLabels.size(); }

    /** 공고·구독 공통 코드 정규화: null 요소를 빼고 앞뒤 공백을 벗긴 뒤 입력 순서를 지키며 중복을 없앤다. 모르는 코드 거절은 호출 쪽이 containsRole로 한다. */
    public static List<String> normalize(List<String> codes) {
        if (codes == null) { return List.of(); }
        return codes.stream().filter(Objects::nonNull).map(String::strip).distinct().toList();
    }

    /**
     * 소분류 라벨을 가운뎃점으로 이은 표시 문자열. maxLength를 넘으면 앞 k개 라벨에 " 외 n개"를 붙여 maxLength 이하가 되는 가장 큰 k(1 이상)를 쓴다.
     * 분류의 소분류 전체를 골랐으면 길이와 무관하게 ALL_ROLES_LABEL("전체 직무")이다.
     */
    public String label(List<String> roleCodes, int maxLength) {
        List<String> labels = roleCodes.stream()
            .map(code -> roleLabel(code).orElseThrow(() -> new IllegalArgumentException("Unknown role code")))
            .toList();
        if (labels.isEmpty()) { throw new IllegalArgumentException("At least one role code is required"); }
        if (new HashSet<>(roleCodes).size() == roleLabels.size()) { return ALL_ROLES_LABEL; }
        String joined = String.join(LABEL_SEPARATOR, labels);
        if (joined.length() <= maxLength) { return joined; }
        for (int kept = labels.size() - 1; kept > 1; kept--) {
            String candidate =
                String.join(LABEL_SEPARATOR, labels.subList(0, kept)) + " 외 " + (labels.size() - kept) + "개";
            if (candidate.length() <= maxLength) { return candidate; }
        }
        return labels.getFirst() + " 외 " + (labels.size() - 1) + "개";
    }

    private static String label(JsonNode node, String owner) {
        String label = text(node, "label", owner);
        if (label.isBlank() || label.length() > MAX_LABEL_LENGTH || label.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalStateException("Label must be 1-" + MAX_LABEL_LENGTH + " characters without control characters: " + owner);
        }
        return label;
    }

    private static String text(JsonNode node, String field, String owner) {
        JsonNode value = node.path(field);
        if (!value.isString()) { throw new IllegalStateException("Missing or non-string " + field + ": " + owner); }
        return value.stringValue();
    }
}
