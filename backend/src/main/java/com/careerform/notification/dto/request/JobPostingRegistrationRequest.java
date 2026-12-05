package com.careerform.notification.dto.request;

import java.time.Instant;
import java.util.List;

/** 등록 요청. roles는 직무 분류의 소분류 코드 배열이고 요청의 role 자유 글자는 받지 않는다(모르는 필드로 무시된다). */
public record JobPostingRegistrationRequest(String company, List<String> roles, String link, Instant opensAt, Instant closesAt) { }
