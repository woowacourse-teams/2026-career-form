package com.careerform.formanalysis.api;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.application.InteractionDecisionService;
import com.careerform.formanalysis.dto.InteractionDecisionRequest;
import com.careerform.formanalysis.dto.InteractionDecisionResponse;

@RestController
@RequiredArgsConstructor
public final class InteractionDecisionController {

    private final InteractionDecisionService interactionDecisionService;

    @PostMapping("/api/v1/generic/interaction-decisions")
    public InteractionDecisionResponse decide(@Valid @RequestBody InteractionDecisionRequest request) {
        return interactionDecisionService.decide(request);
    }
}
