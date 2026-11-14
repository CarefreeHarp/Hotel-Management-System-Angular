package com.example.demo.entities;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.example.demo.entities.enums.FolioConcept;
import com.example.demo.entities.enums.FolioStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

@Data
@Entity
@Table(name = "folio")
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(exclude = { "reservation", "subscription" })
public class Folio {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "folio_id")
    // Identificador del folio. Clave primaria autogenerada para reservas y suscripciones.
    private Integer folioId;
    @JsonIgnore
    @OneToOne
    @JoinColumn(name = "reservation_id", unique = true)
    @OnDelete(action = OnDeleteAction.CASCADE)
    // Reserva opcional y única por folio. Las mensualidades usan subscription en su lugar.
    private Reservation reservation;

    // Suscripción opcional. Una mensualidad tiene un folio y puede registrar varios intentos de pago.
    @JsonIgnore
    @ManyToOne
    @JoinColumn(name = "subscription_id")
    private Subscription subscription;

    // Identificador histórico del cliente, sin clave foránea, para conservar contabilidad tras su baja.
    @Column(name = "billing_client_id")
    private Integer billingClientId;

    // Origen obligatorio del cobro. Se conserva aunque se elimine la suscripción relacionada.
    @Enumerated(EnumType.STRING)
    @Column(name = "concept", nullable = false, length = 20)
    private FolioConcept concept;

    // Fecha de cobro correspondiente a la mensualidad. No cambia si se paga después del vencimiento.
    @Column(name = "billing_date")
    private LocalDate billingDate;

    // Importe final obligatorio de la reserva o mensualidad. Incluye el descuento cuando corresponde.
    @Column(name = "total", nullable = false, precision = 14, scale = 2)
    private BigDecimal total;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    // Estado obligatorio PENDING, PAID o CANCELLED. Lo actualizan los pagos y las cancelaciones.
    private FolioStatus status;
    @Column(name = "issued_at", nullable = false)
    // Fecha de emisión obligatoria, asignada al crear el folio.
    private LocalDateTime issuedAt;

}
