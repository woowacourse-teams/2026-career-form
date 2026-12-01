package com.careerform.notification.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@DisplayName("푸시 payload")
public class PushPayloadTest {
    private static final Instant NOW = Instant.parse("2030-01-01T00:00:00Z");

    @Test
    @DisplayName("공고 ID, 회사, 직무 라벨, 직무 코드 배열, 링크, 접수 시작, 마감, FCM 요청 시각만 싣고 roles는 role 바로 뒤에 온다")
    public void serializesPostingFieldsAsJson() {
        var posting = new JobPosting("0123456789abcdef0123456789abcdef", "합성 회사", "백엔드·프론트엔드", List.of("IT.BACKEND", "IT.FRONTEND"),
            "https://careers.example.test/jobs/1", NOW.minusSeconds(60), NOW.plusSeconds(3600), NOW.minusSeconds(120));
        var text = new String(PushPayload.of(posting, NOW), StandardCharsets.UTF_8);
        var json = JsonMapper.builder().build().readTree(text);
        assertThat(json.path("id").asString()).isEqualTo("0123456789abcdef0123456789abcdef");
        assertThat(json.path("company").asString()).isEqualTo("합성 회사");
        assertThat(json.path("role").asString()).isEqualTo("백엔드·프론트엔드");
        assertThat(json.path("roles").isArray()).isTrue();
        assertThat(json.path("roles").values()).extracting(JsonNode::asString).containsExactly("IT.BACKEND", "IT.FRONTEND");
        assertThat(json.path("link").asString()).isEqualTo("https://careers.example.test/jobs/1");
        assertThat(json.path("opensAt").asString()).isEqualTo("2029-12-31T23:59:00Z");
        assertThat(json.path("closesAt").asString()).isEqualTo("2030-01-01T01:00:00Z");
        assertThat(json.path("sentAt").asString()).isEqualTo("2030-01-01T00:00:00Z");
        assertThat(json.has("registeredAt")).isFalse();
        assertThat(json.size()).isEqualTo(8);
        assertThat(text).contains("\"role\":\"백엔드·프론트엔드\",\"roles\":[\"IT.BACKEND\",\"IT.FRONTEND\"],\"link\":");
    }

    @Test
    @DisplayName("직무가 없는 레거시 공고는 role과 roles 필드를 모두 생략한다")
    public void omitsRoleFieldsForLegacyPosting() {
        var posting = new JobPosting("0123456789abcdef0123456789abcdef", "합성 회사", null, null, "https://careers.example.test/jobs/2",
            NOW.minusSeconds(60), NOW.plusSeconds(3600), NOW.minusSeconds(120));
        var json = JsonMapper.builder().build().readTree(new String(PushPayload.of(posting, NOW), StandardCharsets.UTF_8));
        assertThat(json.has("role")).isFalse();
        assertThat(json.has("roles")).isFalse();
        assertThat(json.size()).isEqualTo(6);
        assertThat(json.path("sentAt").asString()).isEqualTo("2030-01-01T00:00:00Z");
        assertThat(json.path("company").asString()).isEqualTo("합성 회사");
    }

    @Test
    @DisplayName("roles 없이 자유 글자 role만 있는 레거시 공고는 role을 그대로 싣고 roles만 생략한다")
    public void keepsLegacyFreeTextRoleWithoutRoles() {
        var posting = new JobPosting("0123456789abcdef0123456789abcdef", "합성 회사", "합성 직무", null, "https://careers.example.test/jobs/3",
            NOW.minusSeconds(60), NOW.plusSeconds(3600), NOW.minusSeconds(120));
        var text = new String(PushPayload.of(posting, NOW), StandardCharsets.UTF_8);
        var json = JsonMapper.builder().build().readTree(text);
        assertThat(json.path("role").asString()).isEqualTo("합성 직무");
        assertThat(json.has("roles")).isFalse();
        assertThat(json.size()).isEqualTo(7);
        assertThat(text).contains("\"role\":\"합성 직무\",\"link\":");
    }

    @Test
    @DisplayName("회사 80자, 직무 120자, 링크 1024자에 65자 소분류 코드를 분류 상한인 30개 더한 공고도 암호화 여유를 둔 4KB 한도 안에 든다")
    public void staysUnderWebPushLimitForMaximalInputs() {
        assertThat(maximalRoles()).hasSize(JobCategories.MAX_ROLES).hasSize(30).doesNotHaveDuplicates().allSatisfy(code -> assertThat(code).hasSize(65));
        var payload = PushPayload.of(maximalPosting(), NOW);
        assertThat(payload.length).isLessThanOrEqualTo(PushPayload.MAX_PLAINTEXT_BYTES);
        assertThat(PushPayload.MAX_PLAINTEXT_BYTES + PushPayload.AES128GCM_OVERHEAD_BYTES).isLessThanOrEqualTo(4096);
    }

    /** 대분류 32자 + `.` + 소분류 32자인 합성 코드를 분류 상한(JobCategories.MAX_ROLES)만큼. 분류 검증을 거치지 않고 JobPosting에 직접 넣는다. */
    public static List<String> maximalRoles() {
        return IntStream.range(0, JobCategories.MAX_ROLES).mapToObj(index -> ("R" + symbol(index)).repeat(16) + "." + ("S" + symbol(index)).repeat(16)).toList();
    }

    /** 0~9는 숫자, 10 이상은 A부터 한 글자. 코드 형식 [A-Z0-9_] 안에서 서로 다른 코드를 만든다. */
    private static String symbol(int index) {
        return index < 10 ? String.valueOf(index) : String.valueOf((char) ('A' + index - 10));
    }

    /** 회사 80자, 직무 라벨 120자, 링크 1024자, 분류 상한 개수의 소분류 코드를 실은 상한 공고. */
    public static JobPosting maximalPosting() {
        var link = "https://careers.example.test/" + "a".repeat(1024 - "https://careers.example.test/".length());
        return new JobPosting("0123456789abcdef0123456789abcdef", "회".repeat(80), "직".repeat(120), maximalRoles(), link,
            NOW.minusSeconds(60), NOW.plusSeconds(3600), NOW.minusSeconds(120));
    }
}
