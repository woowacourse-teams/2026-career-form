package com.careerform.formanalysis.policy.domain;

import java.util.Locale;
import java.util.regex.Pattern;

/** 커리어링크 플랫폼의 지원서 작성 화면. 회사마다 하위 도메인이 다르다. 화면 구조는 정책 지문이 확인한다. */
public final class CareerlinkApplicantSite {
    private static final Pattern COMPANY_HOST = Pattern.compile("(?:[a-z0-9-]+\\.)+careerlink\\.kr\\.?");
    private static final String APPLY_PATH = "/jobs/apply";

    private CareerlinkApplicantSite() {
    }

    public static boolean matches(String host, String pathPattern) {
        return host != null
            && COMPANY_HOST.matcher(host.toLowerCase(Locale.ROOT)).matches()
            && APPLY_PATH.equals(pathPattern);
    }
}
