package com.example.demo.dto;

import com.example.demo.entities.enums.FolioConcept;
import com.example.demo.entities.enums.PaymentStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Historial de mensualidades conservado incluso después de cancelar o eliminar el cliente. */
public record SubscriptionReceipt(Integer folioId, FolioConcept concept,
        LocalDate billingDate, BigDecimal total, String status, List<Attempt> payments) {
    public record Attempt(Integer paymentId, BigDecimal amount, PaymentStatus status, LocalDateTime paidAt) { }
}
