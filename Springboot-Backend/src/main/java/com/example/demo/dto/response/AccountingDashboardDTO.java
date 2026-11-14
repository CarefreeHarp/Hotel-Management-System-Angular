package com.example.demo.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Solo agregados para contabilidad. No transporta entidades, clientes ni movimientos individuales. */
public record AccountingDashboardDTO(
    LocalDate from,
    LocalDate to,
    FinancialSummaryDTO financial,
    StaySummaryDTO stays,
    List<StatusCountDTO> statuses,
    List<TrendPointDTO> trend,
    List<RoomRankingDTO> roomTypes,
    List<ServiceRankingDTO> services
) {
    public record FinancialSummaryDTO(
        BigDecimal payments,
        BigDecimal refunds,
        BigDecimal netCollected,
        BigDecimal outstanding,
        BigDecimal reservationPayments,
        BigDecimal subscriptionPayments
    ) { }

    public record StaySummaryDTO(
        double averageNights,
        double averageGuests
    ) { }

    public record StatusCountDTO(
        String status,
        long reservations,
        double percentage
    ) { }

    public record TrendPointDTO(
        LocalDate date,
        long reservations
    ) { }

    public record RoomRankingDTO(
        String name,
        long reservations,
        long nights
    ) { }

    public record ServiceRankingDTO(
        String name,
        long quantity,
        BigDecimal value
    ) { }

}
