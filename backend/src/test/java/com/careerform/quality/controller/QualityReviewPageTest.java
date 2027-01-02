package com.careerform.quality.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

@DisplayName("검토 페이지 정적 자원")
class QualityReviewPageTest {

    @Test
    @DisplayName("/quality/review/는 검토 페이지로 넘어간다")
    void forwardsToTheReviewPage() {
        assertThat(new QualityPageController().review()).isEqualTo("forward:/quality/review/index.html");
    }

    @Test
    @DisplayName("기존 quality 로그인 틀을 그대로 쓰고 로그인 뒤에 검토 모듈을 불러온다")
    void reusesTheQualityLoginShell() throws IOException {
        String index = read("static/quality/review/index.html");

        assertThat(index).contains("/quality/quality.css", "/quality/login.js",
            "data-app=\"/quality/review/review.js\"", "id=\"login-form\"", "id=\"management-panel\"");
        assertThat(read("static/quality/login.js")).contains("dataset.app");
    }

    @Test
    @DisplayName("색, 폭, 탭, 패널, 표는 평가 화면의 스타일을 같이 쓴다")
    void sharesTheEvaluationDesignSystem() throws IOException {
        String index = read("static/quality/review/index.html");

        assertThat(index).contains("/evaluations/styles.css", "/quality/review/review.css",
            "id=\"cf-eval-preview\"", "class=\"page-nav\"");
    }

    @Test
    @DisplayName("수치 세 개, 검토 대기, 정책 목록의 자리가 있고 입력란은 로그인 비밀번호 하나뿐이다")
    void hasThePlacesThePageFills() throws IOException {
        String index = read("static/quality/review/index.html");

        assertThat(index).contains("id=\"review-number-waiting\"", "id=\"review-number-policies\"",
            "id=\"review-number-share\"", "id=\"review-waiting\"", "id=\"review-sheet\"", "id=\"review-policies\"",
            "id=\"review-status\"");
        assertThat(index.split("<input", -1)).hasSize(2);
        assertThat(index).doesNotContain("<textarea", "<select");
    }

    @Test
    @DisplayName("quality의 보안 헤더가 막는 인라인 스크립트와 인라인 스타일을 쓰지 않는다")
    void usesNoInlineScriptOrStyle() throws IOException {
        String index = read("static/quality/review/index.html");
        String script = read("static/quality/review/review.js");

        assertThat(index).doesNotContain("<style", " style=", "onclick=", "javascript:");
        assertThat(index).doesNotContainPattern("<script(?![^>]*\\ssrc=)");
        assertThat(script).doesNotContain("innerHTML", "insertAdjacentHTML", "document.write", "eval(");
    }

    @Test
    @DisplayName("검토 모듈은 quality 로그인 정보로 검토 API만 부르고 브라우저에 아무것도 저장하지 않는다")
    void callsOnlyTheReviewApi() throws IOException {
        String script = read("static/quality/review/review.js");

        assertThat(script).contains("../access.js", "\"/api/v1/quality/review\"", "\"/summary\"", "\"/sheets\"",
            "\"/policies\"", "/decision", "/sites/");
        assertThat(script).doesNotContain("localStorage", "sessionStorage", "document.cookie", "indexedDB");
    }

    private static String read(String path) throws IOException {
        return new ClassPathResource(path).getContentAsString(StandardCharsets.UTF_8);
    }
}
