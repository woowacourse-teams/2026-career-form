package com.careerform.formanalysis.controller;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.dto.SectionClassificationRequest;
import com.careerform.formanalysis.dto.SectionClassificationResponse;
import com.careerform.formanalysis.service.SectionClassificationService;

@RestController
@RequiredArgsConstructor
public final class SectionClassificationController {

    private final SectionClassificationService service;

    @PostMapping("/api/v1/generic/sections/classify")
    public SectionClassificationResponse classify(@Valid @RequestBody SectionClassificationRequest request) {
        return service.classify(request);
    }
}
