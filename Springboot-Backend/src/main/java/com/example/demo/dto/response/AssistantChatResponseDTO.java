package com.example.demo.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Respuesta del asistente. reply es el texto del modelo; selection sale de la última cotización real de
 * BookingService en este turno (null si no cotizó). Angular dibuja el precio y «Continuar reserva» solo con
 * selection, así el modelo nunca decide un importe.
 */
public record AssistantChatResponseDTO(
    String reply,
    Selection selection
) {
    public record Selection(
        Integer roomTypeId,
        String roomTypeName,
        String mainPhoto,
        LocalDate checkIn,
        LocalDate checkOut,
        Integer guests,
        long nights,
        List<QuoteServiceDTO> services,
        BigDecimal subtotal,
        BigDecimal total,
        boolean discountApplied
    ) {
        public static Selection fromQuote(Integer roomTypeId, BookingQuoteDTO quote) {
            return new Selection(
                roomTypeId,
                quote
                    .roomType()
                    .name(),
                quote
                    .roomType()
                    .mainPhoto(),
                quote.checkInDate(),
                quote.checkOutDate(),
                quote.guestCount(),
                quote.nights(),
                quote.services(),
                quote.subtotal(),
                quote.total(),
                quote.discountApplied()
            );
        }
    }
}
