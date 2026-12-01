package com.careerform.evaluation.dto.response;

import java.util.List;

/** 고를 수 있는 공급자. 첫 항목이 기본 공급자, {@code defaultModel}은 그 공급자의 기본 모델이다. */
public record ProviderView(String provider, String defaultModel, List<String> models) {
}
