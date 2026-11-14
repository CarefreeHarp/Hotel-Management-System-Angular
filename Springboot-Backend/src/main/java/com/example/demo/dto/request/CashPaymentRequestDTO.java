package com.example.demo.dto.request;

import com.example.demo.entities.Payment;
import java.math.BigDecimal;

/** Importe recibido del operario. El servidor fija el método de pago. */
public record CashPaymentRequestDTO(BigDecimal amount) {
    public Payment toPayment() {
        return Payment
            .builder()
            .amount(amount)
            .build();
    }
}
