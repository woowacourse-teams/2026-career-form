package com.careerform.formanalysis.api.controller;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.api.dto.request.GenericFieldsRequest;
import com.careerform.formanalysis.api.dto.response.GenericFieldsResponse;
import com.careerform.formanalysis.application.service.GenericFieldsService;

@RestController
@RequiredArgsConstructor
public final class GenericFieldsController {

    private final GenericFieldsService genericFieldsService;

    @PostMapping("/api/v1/generic/fields/analyze")
    public GenericFieldsResponse analyze(@Valid @RequestBody GenericFieldsRequest request) {
        return genericFieldsService.analyze(request);
    }
}
