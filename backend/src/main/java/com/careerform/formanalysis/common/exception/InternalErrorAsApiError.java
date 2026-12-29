package com.careerform.formanalysis.common.exception;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** 처리하지 못한 예외를 {@code {code, message}} 형식의 500으로 돌려주는 컨트롤러에 붙인다. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface InternalErrorAsApiError {
}
