package com.careerform.formanalysis.policy.domain;

import java.util.Locale;

/** 롯데그룹 통합 채용의 지원서 작성 화면. 호스트와 경로만 보며, 화면 구조는 정책 지문이 확인한다. */
public final class LotteApplicantSite {
    private static final String HOST = "recruit.lotte.co.kr";
    private static final String WRITE_PATH = "/apply/write/*";

    private LotteApplicantSite() {
    }

    public static boolean matches(String host, String pathPattern) {
        return host != null && HOST.equals(normalized(host)) && WRITE_PATH.equals(pathPattern);
    }

    private static String normalized(String host) {
        String lower = host.toLowerCase(Locale.ROOT);
        return lower.endsWith(".") ? lower.substring(0, lower.length() - 1) : lower;
    }
}
