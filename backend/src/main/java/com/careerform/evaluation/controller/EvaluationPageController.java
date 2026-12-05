package com.careerform.evaluation.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

import com.careerform.evaluation.config.ConditionalOnProtectedEvaluation;

/** AI 평가 화면. 품질 확인 로그인 틀을 쓰며 평가 기능이 켜졌을 때만 연다. */
@Controller
@ConditionalOnProtectedEvaluation
public final class EvaluationPageController {

    @GetMapping({"/evaluations", "/evaluations/"})
    public String index() {
        return "forward:/evaluations/index.html";
    }
}
