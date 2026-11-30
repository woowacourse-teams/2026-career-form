package com.careerform.formanalysis.generic;

import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

import com.careerform.formanalysis.dto.GenericFieldsRequest;

@RestController
@RequiredArgsConstructor
public final class GenericFieldsController {

    private final GenericFieldsService service;

    @PostMapping("/api/v1/generic/fields/analyze")
    public GenericFieldsResponse analyze(@Valid @RequestBody GenericFieldsRequest request) {
        return service.analyze(request);
    }
}
