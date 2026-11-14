package com.example.demo.dto.response;

import com.example.demo.entities.Folio;
import com.example.demo.entities.Payment;
import com.example.demo.entities.enums.FolioConcept;
import com.example.demo.entities.enums.PaymentStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Historial de mensualidades conservado incluso después de cancelar o eliminar el cliente. */
public record SubscriptionReceiptDTO(
    Integer folioId,
    FolioConcept concept,
    LocalDate billingDate,
    BigDecimal total,
    String status,
    List<AttemptDTO> payments
) {
    /** Proyecta el periodo del folio y sus intentos sin depender de que la suscripción todavía exista. */
    public static SubscriptionReceiptDTO fromFolio(
        Folio folio,
        List<Payment> payments
    ) {
        return new SubscriptionReceiptDTO(
            folio.getFolioId(),
            folio.getConcept(),
            folio.getBillingDate(),
            folio.getTotal(),
            folio
                .getStatus()
                .name(),
            payments
                .stream()
                .map(AttemptDTO::fromPayment)
                .toList()
        );
    }

    public record AttemptDTO(
        Integer paymentId,
        BigDecimal amount,
        PaymentStatus status,
        LocalDateTime paidAt
    ) {
        public static AttemptDTO fromPayment(Payment payment) {
            return new AttemptDTO(
                payment.getPaymentId(),
                payment.getAmount(),
                payment.getStatus(),
                payment.getPaidAt()
            );
        }
    }
}
