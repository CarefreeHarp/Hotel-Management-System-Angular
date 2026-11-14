package com.example.demo.dto.request;

import com.example.demo.entities.Payment;
import java.math.BigDecimal;

/**
 * Recibe el importe y los datos de tarjeta para validar el pago solicitado.
 * La conversión los entrega como campos transitorios. No se guardan ni se incluyen en las respuestas.
 */
public record CardPaymentRequestDTO(
    BigDecimal amount,
    String cardholderName,
    String cardNumber,
    String expiryDate,
    String securityCode
) {
    public Payment toPayment() {
        return Payment
            .builder()
            .amount(amount)
            .cardholderName(cardholderName)
            .cardNumber(cardNumber)
            .expiryDate(expiryDate)
            .securityCode(securityCode)
            .build();
    }

    // Evita incluir las credenciales en la representación usada por registros de diagnóstico.
    @Override
    public String toString() {
        return "CardPaymentRequestDTO[redacted]";
    }
}
