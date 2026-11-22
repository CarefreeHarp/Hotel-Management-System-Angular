package com.example.demo.dto.request;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record WompiAmountRequestDTO(
    @NotNull @DecimalMin("0.01") BigDecimal amount
) {}
