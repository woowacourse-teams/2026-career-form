package com.careerform.formanalysis.common.exception;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;

import com.careerform.formanalysis.adapter.field.api.controller.FieldsAnalysisController;
import com.careerform.formanalysis.adapter.preparation.api.controller.PreparationAnalysisController;
import com.careerform.formanalysis.generic.field.api.controller.GenericFieldsController;
import com.careerform.formanalysis.generic.interaction.api.controller.InteractionDecisionController;
import com.careerform.formanalysis.generic.section.api.controller.SectionClassificationController;
import com.careerform.formanalysis.policy.api.controller.ExecutionPolicyController;
import com.careerform.formanalysis.policy.api.controller.PolicyVersionsController;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(basePackageClasses = {
    PreparationAnalysisController.class,
    FieldsAnalysisController.class,
    SectionClassificationController.class,
    GenericFieldsController.class,
    InteractionDecisionController.class,
    ExecutionPolicyController.class,
    PolicyVersionsController.class
})
public final class FormAnalysisExceptionHandler {

    @ExceptionHandler({
        InvalidSnapshotException.class,
        MethodArgumentNotValidException.class,
        HandlerMethodValidationException.class,
        HttpMessageNotReadableException.class
    })
    public ResponseEntity<ApiError> invalidRequest() {
        return ResponseEntity.badRequest().body(new ApiError(
            "INVALID_REQUEST",
            "지원서 snapshot 요청을 처리할 수 없습니다"
        ));
    }

    public record ApiError(String code, String message) {
    }
}
