package com.example.demo.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record WompiTransactionRequestDTO(
    @NotBlank @Pattern(regexp = "[a-zA-Z0-9_-]{1,100}") String transactionId
) {}
