package com.careerform.evaluation.dto.response;

import java.util.List;

import com.careerform.evaluation.domain.ProviderRegistration;

public record RegistrationsView(List<KeyView> keys, List<ProviderRegistration> registrations) {
}
