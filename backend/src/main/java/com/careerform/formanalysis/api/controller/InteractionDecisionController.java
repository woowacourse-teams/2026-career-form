package com.careerform.formanalysis.api.controller;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.application.service.InteractionDecisionService;
import com.careerform.formanalysis.api.dto.request.InteractionDecisionRequest;
import com.careerform.formanalysis.api.dto.response.InteractionDecisionResponse;
import com.careerform.formanalysis.exception.InternalErrorAsApiError;

@InternalErrorAsApiError
@RestController
@RequiredArgsConstructor
public final class InteractionDecisionController {

    private final InteractionDecisionService interactionDecisionService;

    @PostMapping("/api/v1/generic/interaction-decisions")
    public InteractionDecisionResponse decide(@Valid @RequestBody InteractionDecisionRequest request) {
        return interactionDecisionService.decide(request);
    }
}
