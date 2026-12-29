package com.careerform.formanalysis.adapter.preparation.api.controller;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;

import com.careerform.formanalysis.adapter.preparation.api.controller.PreparationAnalysisController;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.ClientCapabilities;
import com.careerform.formanalysis.adapter.preparation.application.service.PreparationAnalysisService;
import com.careerform.formanalysis.adapter.preparation.api.dto.request.PreparationAnalysisRequest;

class PreparationAnalysisControllerCapabilitiesTest {

    @Test
    void acceptsExactCommaSeparatedCapabilities() {
        PreparationAnalysisService service = mock(PreparationAnalysisService.class);
        PreparationAnalysisRequest request = mock(PreparationAnalysisRequest.class);
        PreparationAnalysisController controller = new PreparationAnalysisController(service);

        controller.analyze(request, "address-search-v1");

        verify(service).analyze(request, ClientCapabilities.from("address-search-v1"));
    }

    @Test
    void doesNotInferCapabilitiesFromSimilarNames() {
        PreparationAnalysisService service = mock(PreparationAnalysisService.class);
        PreparationAnalysisRequest request = mock(PreparationAnalysisRequest.class);

        new PreparationAnalysisController(service).analyze(
            request, "address-search-v1-extra"
        );

        verify(service).analyze(eq(request), argThat(capabilities -> !capabilities.addressSearch()));
    }
}
