package com.careerform.profileimport.infrastructure.config;

import com.careerform.address.service.AddressRateLimiter;

/** 주소 검색과 호출 횟수를 나눠 세는 프로필 가져오기 전용 제한. */
public record ProfileImportRateLimit(AddressRateLimiter limiter) {
}
