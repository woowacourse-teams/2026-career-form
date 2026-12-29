package com.careerform.formanalysis.common.exception;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.careerform.formanalysis.common.exception.FormAnalysisExceptionHandler.ApiError;

/**
 * 모든 예외를 받으면 415, 406 같은 요청 형식 오류도 500이 된다. 그래서 표시한 컨트롤러에만 적용하고,
 * 400 처리({@link FormAnalysisExceptionHandler})보다 뒤에 본다.
 */
@RestControllerAdvice(annotations = InternalErrorAsApiError.class)
public final class FormAnalysisFailureHandler {

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> internalError() {
        return ResponseEntity.internalServerError().body(new ApiError(
            "INTERNAL_ERROR",
            "지원서 분석을 처리할 수 없습니다"
        ));
    }
}
