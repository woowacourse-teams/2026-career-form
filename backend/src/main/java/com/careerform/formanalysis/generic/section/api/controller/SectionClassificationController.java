package com.careerform.formanalysis.generic.section.api.controller;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.generic.section.api.dto.request.SectionClassificationRequest;
import com.careerform.formanalysis.generic.section.api.dto.response.SectionClassificationResponse;
import com.careerform.formanalysis.generic.section.application.service.SectionClassificationService;

@RestController
@RequiredArgsConstructor
public final class SectionClassificationController {

    private final SectionClassificationService sectionClassificationService;

    @PostMapping("/api/v1/generic/sections/classify")
    public SectionClassificationResponse classify(@Valid @RequestBody SectionClassificationRequest request) {
        return sectionClassificationService.classify(request);
    }
}
