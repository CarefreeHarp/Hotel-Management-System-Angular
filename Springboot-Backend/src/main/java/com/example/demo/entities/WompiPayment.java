package com.example.demo.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Builder
@Entity
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "wompi_payments", indexes = {
    @Index(name = "ix_wompi_payments_work", columnList = "status,next_check_at"),
    @Index(name = "ix_wompi_payments_client", columnList = "client_id,kind,status")
})
public class WompiPayment {
    public enum Kind {
        BOOKING,
        RESERVATION_BALANCE,
        SUBSCRIBE,
        SETTLE,
        RENEW
    }

    public enum Status {
        OPEN,
        QUEUED,
        PENDING,
        APPROVED,
        DECLINED,
        REFUND_REQUIRED,
        REFUND_SUBMITTED,
        REFUNDED,
        REFUND_REVIEW
    }

    // Referencia única de comercio. Persiste aunque ya se haya borrado la retención.
    @Id
    @Column(length = 64)
    private String reference;

    // Identifica la operación que el servidor debe formalizar después del pago.
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 25)
    private Kind kind;

    // Separa el estado del intento de los folios y reservas ya formalizados.
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 25)
    private Status status;

    // Propietario autorizado al crear el intento. También limita la lectura del resultado.
    @Column(name = "client_id", nullable = false)
    private Integer clientId;

    // Importe exacto firmado, expresado en centavos de COP.
    @Column(nullable = false)
    private long amountInCents;

    // Fecha límite para iniciar un checkout. Los pagos tardíos conservan su referencia.
    private Instant expiresAt;

    // Fecha real en que el procesador puede volver a consultar el intento.
    @Column(name = "next_check_at", nullable = false)
    private Instant nextCheckAt;

    // Identificador único devuelto por Wompi. Impide aplicar un cobro a otro intento.
    @Column(unique = true, length = 100)
    private String transactionId;

    // Identificador del reembolso si Wompi confirma que recibió la solicitud.
    @Column(length = 100)
    private String refundId;

    // Identificador de la unidad contratada en el checkout inicial.
    private Integer roomId;

    // Identificador de la reserva para un abono o tras formalizar un checkout inicial.
    private Integer reservationId;

    // Cotización fijada antes de redirigir. Conserva importes y servicios al aplicar el cobro.
    @Lob
    private String bookingQuote;

    // Medio autorizado para este cobro de suscripción. Nunca contiene datos de la tarjeta.
    private Long paymentSourceId;

    // Identifica el plan exacto durante una renovación o regularización.
    private Integer subscriptionId;

    // Vencimiento del plan que se está cobrando. Evita aplicar el mismo cobro a otro ciclo.
    private LocalDate renewalDate;
}
