package com.example.demo.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Presenta la cotización de una estancia antes de confirmar la reserva.
 * El servicio calcula las noches, los importes y el beneficio. Esta respuesta no asigna habitación ni guarda precios.
 */
public record BookingQuoteDTO(
    QuoteRoomTypeDTO roomType,
    LocalDate checkInDate,
    LocalDate checkOutDate,
    Integer guestCount,
    long nights,
    BigDecimal stayTotal,
    List<QuoteServiceDTO> services,
    BigDecimal subtotal,
    BigDecimal total,
    boolean discountApplied
) {
}
