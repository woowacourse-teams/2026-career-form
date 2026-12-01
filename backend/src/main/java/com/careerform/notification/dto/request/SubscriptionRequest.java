package com.careerform.notification.dto.request;

import java.util.List;

/** 브라우저 구독 JSON에 선택 필드 roles(받을 소분류 코드 배열)를 더한 모양. roles가 없으면 기존 선택을 유지한다. */
public record SubscriptionRequest(String endpoint, Long expirationTime, Keys keys, List<String> roles) {
    public record Keys(String p256dh, String auth) {
        @Override public String toString() { return "Keys[redacted]"; }
    }

    @Override public String toString() { return "SubscriptionRequest[redacted]"; }
}
