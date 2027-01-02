package com.careerform.quality.controller;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
@ConditionalOnProperty(prefix = "career-form.quality", name = "enabled", havingValue = "true")
public final class QualityPageController {
    @GetMapping({"/quality", "/quality/"})
    public String index() { return "forward:/quality/index.html"; }

    /** 범용 칸 매칭 결과의 검토 페이지. 로그인은 페이지가 기존 quality 방식으로 받는다. */
    @GetMapping({"/quality/review", "/quality/review/"})
    public String review() {
        return "forward:/quality/review/index.html";
    }
}
