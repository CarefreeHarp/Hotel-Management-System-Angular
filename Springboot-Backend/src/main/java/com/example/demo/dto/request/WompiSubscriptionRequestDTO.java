package com.example.demo.dto.request;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record WompiSubscriptionRequestDTO(
    @NotBlank @Size(max = 200) String cardToken,
    @NotBlank @Size(max = 4096) String acceptanceToken,
    @NotBlank @Size(max = 4096) String personalDataToken,
    @AssertTrue boolean recurringAuthorized
) {}
