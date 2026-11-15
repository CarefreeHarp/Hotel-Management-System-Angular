package com.example.demo.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Captura del resumen y de las gráficas visibles al solicitar el informe. */
public record AccountingReportRequestDTO(
    @NotNull LocalDate from,
    @NotNull LocalDate to,
    @NotNull @Valid FinancialDTO financial,
    @NotNull @Valid StaysDTO stays,
    @NotNull @Size(min = 4, max = 4) List<@NotBlank @Size(max = 2800000) String> charts
) {
    public record FinancialDTO(
        @NotNull BigDecimal payments,
        @NotNull BigDecimal refunds,
        @NotNull BigDecimal netCollected,
        @NotNull BigDecimal outstanding,
        @NotNull BigDecimal reservationPayments,
        @NotNull BigDecimal subscriptionPayments
    ) { }

    public record StaysDTO(
        @NotNull Double averageNights,
        @NotNull Double averageGuests
    ) { }
}
