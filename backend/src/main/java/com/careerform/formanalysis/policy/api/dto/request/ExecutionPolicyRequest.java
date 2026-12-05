package com.careerform.formanalysis.policy.api.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ExecutionPolicyRequest(
    @NotBlank
    @Size(max = 253)
    @Pattern(
        regexp = "^(?:[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?\\.)*"
            + "[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?(?::[0-9]{1,5})?$"
    )
    String host,
    @NotBlank
    @Size(max = 512)
    @Pattern(regexp = "^/[^?#]*$")
    String pathPattern
) {
}
