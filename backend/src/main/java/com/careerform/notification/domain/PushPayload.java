package com.careerform.notification.domain;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonInclude;
import tools.jackson.databind.json.JsonMapper;

import com.careerform.notification.domain.JobPosting.View;

/**
 * 푸시 payload: 공고 ID, 회사, 직무 라벨과 코드 배열, 링크, 접수 시작, 마감, FCM 요청 시각.
 * 레거시 공고는 코드 배열을 생략하되 기존 자유 글자 라벨은 유지하고 라벨도 없을 때만 생략한다. 암호화 뒤에도 Web Push 4KB 한도 안에 든다.
 */
public final class PushPayload {
    /** aes128gcm 헤더 86바이트 + 패딩 구분자 1바이트 + GCM 태그 16바이트. */
    public static final int AES128GCM_OVERHEAD_BYTES = 103;
    public static final int MAX_PLAINTEXT_BYTES = 3900;
    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private PushPayload() { }

    /** 목록 항목과 같은 필드에 sentAt(FCM 요청 시각)을 더한 모양. 확장은 sentAt으로 표시 지연을 계측한다. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Message(
        String id,
        String company,
        String role,
        List<String> roles,
        String link,
        Instant opensAt,
        Instant closesAt,
        Instant sentAt
    ) { }

    public static byte[] of(JobPosting posting, Instant sentAt) {
        View view = posting.view();
        byte[] bytes =
            MAPPER.writeValueAsBytes(new Message(view.id(), view.company(), view.role(), view.roles(), view.link(), view.opensAt(),
            view.closesAt(), Objects.requireNonNull(sentAt)));
        if (bytes.length > MAX_PLAINTEXT_BYTES) {
            throw new IllegalStateException("Push payload exceeds " + MAX_PLAINTEXT_BYTES + " bytes");
        }
        return bytes;
    }
}
