package com.careerform.evaluation.dto;

import java.util.List;

import com.careerform.evaluation.provider.ProviderRegistration;

public record RegistrationsView(List<KeyView> keys, List<ProviderRegistration> registrations) {
}
