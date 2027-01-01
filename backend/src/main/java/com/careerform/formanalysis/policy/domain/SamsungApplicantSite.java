package com.careerform.formanalysis.policy.domain;

import java.util.Locale;

/** 삼성 채용 사이트의 지원서 작성 화면. 화면 구조는 정책 지문이 확인한다. */
public final class SamsungApplicantSite {
    private static final String HOST = "www.samsungcareers.com";
    private static final String APPLY_PATH = "/resume/modify";

    private SamsungApplicantSite() {
    }

    public static boolean matches(String host, String pathPattern) {
        return host != null
            && HOST.equals(withoutTrailingDot(host.toLowerCase(Locale.ROOT)))
            && APPLY_PATH.equals(pathPattern);
    }

    private static String withoutTrailingDot(String host) {
        if (host.endsWith(".")) {
            return host.substring(0, host.length() - 1);
        }
        return host;
    }
}
